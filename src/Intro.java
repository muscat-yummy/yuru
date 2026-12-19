package yuru;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;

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
    boolean consume = owner == Y.mc().currentScreen && System.nanoTime() - start < 1450000000L;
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
    if (owner != Y.mc().currentScreen || t >= 1.45f) {
      owner = null;
      return;
    }
    float fade = 1 - smooth((t - 1.05f) / .4f),
        rise = smooth(t / .48f),
        word = smooth((t - .19f) / .39f);
    int w = g.getScaledWindowWidth(), h = g.getScaledWindowHeight();
    float scale = Math.min(w / 760f, h / 428f);
    boolean dark = Y.dark;
    var m = g.getMatrices();
    g.draw();
    m.push();
    m.translate(0, 0, 500);
    try {
      int alpha = (int) (fade * 255) << 24;
      g.fillGradient(
          0, 0, w, h, alpha | (dark ? 0x151b25 : 0xf8faff), alpha | (dark ? 0x212d3e : 0xe4ecf7));
      g.draw();
      m.translate(w * .5f, h * .5f, 0);
      m.scale(scale, scale, 1);
      m.push();
      m.translate(0, -21 + 10 * (1 - rise), 0);
      float z = .82f + .18f * rise + .024f * (float) Math.sin(Math.PI * smooth((t - .25f) / .39f));
      m.scale(z, z, 1);
      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.setShaderColor(1, 1, 1, fade * rise);
      g.drawTexture(Ui.logo, -37, -37, 74, 74, 0f, 0f, 256, 256, 256, 256);
      RenderSystem.setShaderColor(1, 1, 1, 1);
      m.pop();
      String s = "Yuru Client";
      if (word * fade > .01f)
        Ui.draw(
            g,
            s,
            -Ui.width(s, 23, true) * .5f,
            32 + 8 * (1 - word),
            ((int) (255 * fade * word) << 24) | (dark ? 0xf3f6ff : 0x1a2537),
            23,
            true);
      float length = 44 * smooth((t - .37f) / .4f) * fade;
      int[] pair =
          Panel.colors[Math.max(0, Math.min(Panel.colors.length - 1, (int) Y.num("palette", 0)))];
      Edges.shape(
          g,
          -length * .5f,
          68,
          length,
          2,
          1,
          alpha | pair[dark ? 1 : 0],
          (float) (1 / (scale * Y.mc().getWindow().getScaleFactor())));
    } finally {
      RenderSystem.setShaderColor(1, 1, 1, 1);
      RenderSystem.disableBlend();
      m.pop();
    }
  }
}
