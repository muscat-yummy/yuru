package yuru;

import static yuru.Y.*;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.*;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class Scene implements VertexConsumer {
  static final Matrix4f clip = new Matrix4f();
  static Vec3d origin;
  static Object world;
  static Scene pass;
  static boolean rendering;
  static final BufferBuilder buffer = new BufferBuilder(65536);
  int color;

  public static void begin(MatrixStack stack, Camera camera, Matrix4f projection) {
    rendering = true;
    origin = camera.getPos();
    world = mc().world;
    clip.set(projection).mul(stack.peek().getPositionMatrix());
    if (pass != null) {
      var old = buffer.endNullable();
      if (old != null) old.release();
      pass = null;
    }
  }

  static Overlay.Point project(Vec3d pos, boolean clamp) {
    if (origin == null || world != mc().world) return null;
    var v = pos.subtract(origin);
    Vector4f q = clip.transform(new Vector4f((float) v.x, (float) v.y, (float) v.z, 1));
    if (q.w < .05f || !q.isFinite()) return null;
    int w = Overlay.w, h = Overlay.h;
    int x = Math.round(w * .5f * (1 + q.x / q.w)), y = Math.round(h * .5f * (1 - q.y / q.w));
    if (clamp && (x < -40 || x > w + 40 || y < -40 || y > h + 40)) return null;
    return new Overlay.Point(x, y, h * .5 / q.w);
  }

  static void box(Box bb, LivingEntity entity) {
    int l = Integer.MAX_VALUE, t = l, r = Integer.MIN_VALUE, b = r;
    for (int i = 0; i < 8; i++) {
      var p =
          project(
              new Vec3d(
                  (i & 1) == 0 ? bb.minX : bb.maxX,
                  (i & 2) == 0 ? bb.minY : bb.maxY,
                  (i & 4) == 0 ? bb.minZ : bb.maxZ),
              false);
      if (p == null) return;
      l = Math.min(l, p.x());
      r = Math.max(r, p.x());
      t = Math.min(t, p.y());
      b = Math.max(b, p.y());
    }
    if (l > Overlay.w || r < 0 || t > Overlay.h || b < 0) return;
    Overlay.d.drawBorder(l - 1, t - 1, r - l + 3, b - t + 3, 0xaa071526);
    Overlay.d.drawBorder(
        l,
        t,
        Math.max(3, r - l + 1),
        Math.max(3, b - t + 1),
        flag("boxHP")
            ? net.minecraft.util.math.MathHelper.hsvToRgb(
                    Math.min(1, entity.getHealth() / entity.getMaxHealth()) * .33f, .72f, 1)
                | 0xff000000
            : 0xff62dcff);
  }

  public static void tint(
      LivingEntity e,
      MatrixStack m,
      net.minecraft.client.render.entity.model.EntityModel<?> model) {
    if (!rendering
        || !on("Chams")
        || !target(e, "Chams")
        || flag("hiddenOnly") && mc().player.canSee(e)
        || mc().world != e.getWorld()) return;
    if (pass == null) {
      pass = new Scene();
      buffer.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
    }
    pass.color = e instanceof net.minecraft.entity.player.PlayerEntity ? 0x5bafff : 0xff7659;
    pass.color |= (int) (255 * num("opacity", .34)) << 24;
    model.render(m, pass, 0, 0, 1, 1, 1, 1);
  }

  public static void finish() {
    rendering = false;
    if (pass == null) return;
    pass = null;
    var data = buffer.endNullable();
    if (data == null) return;
    RenderSystem.enableBlend();
    RenderSystem.defaultBlendFunc();
    RenderSystem.disableDepthTest();
    RenderSystem.depthMask(false);
    try {
      RenderSystem.setShader(GameRenderer::getPositionColorProgram);
      BufferRenderer.drawWithGlobalProgram(data);
    } finally {
      RenderSystem.depthMask(true);
      RenderSystem.enableDepthTest();
      RenderSystem.disableBlend();
    }
  }

  public VertexConsumer vertex(double x, double y, double z) {
    buffer.vertex(x, y, z).color(color);
    return this;
  }

  public void next() {
    buffer.next();
  }

  public VertexConsumer color(int r, int g, int b, int a) {
    return this;
  }

  public VertexConsumer texture(float u, float v) {
    return this;
  }

  public VertexConsumer overlay(int u, int v) {
    return this;
  }

  public VertexConsumer light(int u, int v) {
    return this;
  }

  public VertexConsumer normal(float x, float y, float z) {
    return this;
  }

  public void fixedColor(int r, int g, int b, int a) {}

  public void unfixColor() {}
}
