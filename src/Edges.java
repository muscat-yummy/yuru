package yuru;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.*;
import org.joml.Matrix4f;

final class Edges {
  private static final int STEPS = 12, COUNT = 4 * (STEPS + 1);
  private static final float[] nx = new float[COUNT], ny = new float[COUNT];

  static {
    for (int i = 0; i < COUNT; i++) {
      double theta = (i / (STEPS + 1) + (i % (STEPS + 1)) / (double) STEPS) * Math.PI / 2;
      nx[i] = (float) Math.cos(theta);
      ny[i] = (float) Math.sin(theta);
    }
  }

  private static void put(BufferBuilder b, Matrix4f m, float x, float y, int color) {
    b.vertex(m, x, y, 0).color(color).next();
  }

  // One physical pixel of coverage along the boundary, independent of GUI scale.
  static void shape(
      DrawContext g, float x, float y, float w, float h, float radius, int color, float pixel) {
    if (w <= 0 || h <= 0) return;
    float r = Math.min(radius, Math.min(w, h) * .5f);
    float inside = Math.max(0, r - pixel * .5f), outside = r + pixel * .5f;
    int transparent = color & 0xffffff;
    var m = g.getMatrices().peek().getPositionMatrix();
    RenderSystem.enableBlend();
    RenderSystem.defaultBlendFunc();
    RenderSystem.disableCull();
    RenderSystem.setShader(GameRenderer::getPositionColorProgram);
    var b = Tessellator.getInstance().getBuffer();
    b.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
    float px = 0, py = 0, ox = 0, oy = 0;
    for (int i = 0; i <= COUNT; i++) {
      int q = i % COUNT, k = q / (STEPS + 1);
      float cx = x + (k == 0 || k == 3 ? w - r : r), cy = y + (k < 2 ? h - r : r);
      float u = cx + inside * nx[q],
          v = cy + inside * ny[q],
          a = cx + outside * nx[q],
          d = cy + outside * ny[q];
      if (i > 0) {
        put(b, m, x + w * .5f, y + h * .5f, color);
        put(b, m, px, py, color);
        put(b, m, u, v, color);
        put(b, m, px, py, color);
        put(b, m, ox, oy, transparent);
        put(b, m, a, d, transparent);
        put(b, m, px, py, color);
        put(b, m, a, d, transparent);
        put(b, m, u, v, color);
      }
      px = u;
      py = v;
      ox = a;
      oy = d;
    }
    BufferRenderer.drawWithGlobalProgram(b.end());
    RenderSystem.enableCull();
    RenderSystem.disableBlend();
  }
}
