package yuru;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.render.*;
import org.joml.Matrix4f;

public final class Intro {
  private static boolean seen;
  private static Screen owner;
  private static long start;

  public static void title(DrawContext g) {
    var c = Y.mc();
    if (c.getOverlay() != null
        || !c.isFinishedLoading()
        || !(c.currentScreen instanceof TitleScreen)) return;
    if (!seen) {
      seen = true;
      if (!Y.flag("skipIntro") && System.getProperty("yuru.join") == null) play(c.currentScreen);
    }
    draw(g);
  }

  static void play(Screen s) {
    Ui.init();
    if (Ui.logo == null) return;
    owner = s;
    start = System.nanoTime();
  }

  static void cancel(Screen screen) {
    if (owner == screen) owner = null;
  }

  public static boolean skip() {
    if (owner == null) return false;
    boolean consume = owner == Y.mc().currentScreen && System.nanoTime() - start < 3000000000L;
    owner = null;
    return consume;
  }

  private static float smooth(float f) {
    f = Math.max(0, Math.min(1, f));
    return f * f * (3 - 2 * f);
  }

  static void draw(DrawContext g) {
    if (owner == null) return;
    float t = (System.nanoTime() - start) * 1e-9f;
    if (owner != Y.mc().currentScreen || t >= 3f) {
      owner = null;
      return;
    }
    float fade = 1 - smooth((t - 2.4f) / .6f),
        reveal = smooth((t - .15f) / .64f),
        slide = smooth((t - 1.02f) / .73f);
    int w = g.getScaledWindowWidth(), h = g.getScaledWindowHeight();
    float scale = Math.min(w / 760f, h / 428f);
    boolean dark = Y.dark;
    int[] pair =
        Panel.colors[Math.max(0, Math.min(Panel.colors.length - 1, (int) Y.num("palette", 0)))];
    int accent = pair[dark ? 1 : 0], ink = dark ? 0xf4f7ff : 0x192039;
    var m = g.getMatrices();
    g.draw();
    m.push();
    m.translate(0, 0, 500);
    try {
      g.fillGradient(
          0,
          0,
          w,
          h,
          rgba(dark ? 0x090e19 : 0xfafcff, fade),
          rgba(dark ? 0x121d30 : 0xe1eafa, fade));
      g.draw();
      m.translate(w * .5f, h * .5f, 0);
      m.scale(scale, scale, 1);
      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.disableCull();
      RenderSystem.setShader(GameRenderer::getPositionColorProgram);
      var b = Tessellator.getInstance().getBuffer();
      b.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
      var mat = m.peek().getPositionMatrix();
      float cx = -62 * slide;
      glow(b, mat, cx, 0, 224, accent, (dark ? .21f : .14f) * fade * reveal);
      float light = fade * smooth(t / .22f);
      for (int i = 1; i <= 38; i++) {
        float a = i * 2.4f, r = 100 + i * 7 + 12 * t;
        float x = (float) Math.cos(a) * r * 1.35f, y = (float) Math.sin(a) * r * .7f;
        float v = (float) (.5 + .5 * Math.sin(i * 7 + t * 3));
        glow(b, mat, x, y, .7f + 1.1f * v, dark ? ink : accent, light * (.12f + v * .47f));
      }
      float orbit = smooth(t / 1.29f);
      double theta = 2.62 + orbit * Math.PI * 2;
      float tail = 1 - smooth((t - .86f) / .53f);
      if (tail > 0) {
        for (int j = 0; j < 108; j++) {
          float f = j / 108f;
          double q = theta - f * 3.1 * tail;
          float x = cx + 100 * (float) Math.cos(q), y = 62 * (float) Math.sin(q) - .29f * (x - cx);
          glow(b, mat, x, y, 2.2f - f * 1.4f, accent, light * tail * (1 - f) * .83f);
          if (j == 0) {
            glow(b, mat, x, y, 15, accent, light * tail * .62f);
            glow(b, mat, x, y, 3.2f, dark ? 0xffffff : accent, light * tail);
          }
        }
      }
      BufferRenderer.drawWithGlobalProgram(b.end());
      RenderSystem.enableCull();
      m.push();
      m.translate(cx, 0, 0);
      float z =
          .64f
              + .36f * reveal
              + .055f * (float) Math.sin(Math.PI * smooth((t - .36f) / .62f))
              - .14f * slide;
      m.scale(z, z, 1);
      m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotation(-.14f * (1 - reveal)));
      RenderSystem.setShaderColor(1, 1, 1, fade * reveal);
      g.drawTexture(Ui.logo, -46, -46, 92, 92, 0f, 0f, 256, 256, 256, 256);
      RenderSystem.setShaderColor(1, 1, 1, 1);
      float twinkle = (float) Math.sin(Math.PI * smooth((t - .68f) / .63f));
      if (twinkle > .01f) {
        b.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        mat = m.peek().getPositionMatrix();
        glow(b, mat, 28, -13, 20, 0xd6ebff, .56f * twinkle);
        glow(b, mat, 28, -13, 7, 0xffffff, twinkle);
        BufferRenderer.drawWithGlobalProgram(b.end());
      }
      m.pop();
      float word = smooth((t - 1.25f) / .56f);
      if (word > 0 && Ui.word != null) {
        m.push();
        m.translate(-6.4f + 17 * (1 - word), -32 + 5 * (1 - word), 0);
        m.scale(.1f, .1f, 1);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(
            (ink >> 16 & 255) / 255f, (ink >> 8 & 255) / 255f, (ink & 255) / 255f, fade * word);
        g.drawTexture(Ui.word, 0, 0, 1024, 512, 0f, 0f, 1024, 512, 1024, 512);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        m.pop();
      } else if (word > 0)
        Ui.draw(
            g,
            "Yuru",
            -4 + 17 * (1 - word),
            -32 + 5 * (1 - word),
            rgba(ink, fade * word),
            42,
            true);
      float pen = -1;
      for (int i = 0; i < 6; i++) {
        String letter = "CLIENT".substring(i, i + 1);
        float u = smooth((t - 1.48f - .055f * i) / .4f);
        if (u > 0) Ui.draw(g, letter, pen, 19 + 6 * (1 - u), rgba(accent, fade * u), 10, true);
        pen += Ui.width(letter, 10, true) + 2.1f;
      }
    } finally {
      RenderSystem.setShaderColor(1, 1, 1, 1);
      RenderSystem.enableCull();
      RenderSystem.disableBlend();
      m.pop();
    }
  }

  private static int rgba(int c, float a) {
    return c | ((int) (255 * Math.min(1, Math.max(0, a))) << 24);
  }

  private static final float[] circle = new float[65];

  static {
    for (int i = 0; i < circle.length; i++) circle[i] = (float) Math.sin(i * Math.PI / 24);
  }

  private static void glow(BufferBuilder b, Matrix4f m, float x, float y, float r, int c, float a) {
    int n = r > 20 ? 1 : 4;
    for (int i = 0; i < 48; i += n) {
      b.vertex(m, x, y, 0).color(rgba(c, a)).next();
      b.vertex(m, x + r * circle[i + 12], y + r * circle[i], 0).color(c).next();
      b.vertex(m, x + r * circle[i + n + 12], y + r * circle[i + n], 0).color(c).next();
    }
  }
}
