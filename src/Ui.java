package yuru;

import com.mojang.blaze3d.systems.RenderSystem;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.*;
import net.minecraft.client.texture.*;
import net.minecraft.util.Identifier;

final class Ui {
  record Glyph(int index, float advance) {}

  static final Map<Integer, Glyph> font = new HashMap<>();
  static Identifier logo, atlas, word;
  static int height;
  static boolean attempted;

  static InputStream resource(String name) throws IOException {
    var stream = Ui.class.getResourceAsStream("/assets/yuru/" + name);
    if (stream == null) throw new FileNotFoundException(name);
    return stream;
  }

  static Identifier upload(String name, NativeImage pixels) {
    var texture = new NativeImageBackedTexture(pixels);
    var id = Y.mc().getTextureManager().registerDynamicTexture("yuru_" + name, texture);
    texture.setFilter(true, false);
    return id;
  }

  static void init() {
    if (attempted) return;
    attempted = true;
    try (var stream = resource("word.png")) {
      word = upload("word", NativeImage.read(stream));
    } catch (IOException ignored) {
    }
    try (var icon = resource("icon.png")) {
      logo = upload("logo", NativeImage.read(icon));
    } catch (Exception e) {
      org.slf4j.LoggerFactory.getLogger("Yuru").warn("Logo", e);
    }
    try (var in = resource("ui.png");
        var file =
            new BufferedReader(new InputStreamReader(resource("ui.txt"), StandardCharsets.UTF_8))) {
      height = Integer.parseInt(file.readLine());
      for (String line; (line = file.readLine()) != null; ) {
        var t = line.split(" ");
        int code = Integer.parseInt(t[0]);
        font.put(
            font.containsKey(code) ? code + 65536 : code,
            new Glyph(Integer.parseInt(t[1]), Float.parseFloat(t[2])));
      }
      NativeImage pixels = NativeImage.read(in);
      for (int y = 0; y < height; y++)
        for (int x = 0; x < pixels.getWidth(); x++)
          pixels.setColor(x, y, (pixels.getColor(x, y) & 255) << 24 | 0xffffff);
      atlas = upload("type", pixels);
    } catch (Exception e) {
      org.slf4j.LoggerFactory.getLogger("Yuru").warn("Typeface", e);
    }
  }

  static float advance(int cp, float em, boolean bold) {
    Glyph glyph = cp <= 65535 ? font.get(cp + (bold ? 65536 : 0)) : null;
    if (atlas != null && glyph != null) return glyph.advance * em / 24f;
    return Y.mc().textRenderer.getWidth(Character.toString(cp)) * em / 8.6f;
  }

  static int width(String text, float em, boolean bold) {
    float w = 0;
    for (int i = 0; i < text.length();) {
      int cp = text.codePointAt(i);
      w += advance(cp, em, bold);
      i += Character.charCount(cp);
    }
    return Math.round(w);
  }

  static void draw(DrawContext d, String s, float x, float y, int color, float em, boolean bold) {
    if (s == null || s.isBlank()) return;
    int offset = bold ? 65536 : 0, start = 0;
    for (int i = 0; i < s.length();) {
      int cp = s.codePointAt(i);
      if (atlas != null && cp <= 65535 && font.containsKey(offset + cp)) {
        i++;
        continue;
      }
      if (i > start) x = batch(d, s.substring(start, i), x, y, color, em, offset);
      var m = d.getMatrices();
      m.push();
      m.translate(x, y, 0);
      m.scale(em / 8.6f, em / 8.6f, 1);
      d.drawText(Y.mc().textRenderer, Character.toString(cp), 0, 0, color, false);
      m.pop();
      x += advance(cp, em, bold);
      i += Character.charCount(cp);
      start = i;
    }
    if (start < s.length()) batch(d, s.substring(start), x, y, color, em, offset);
  }

  static float batch(DrawContext d, String s, float x, float y, int color, float em, int offset) {
    float k = em / 24f;
    var matrix = d.getMatrices().peek().getPositionMatrix();
    float top = y - 3 * k, bottom = top + 32 * k;
    RenderSystem.enableBlend();
    RenderSystem.defaultBlendFunc();
    RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
    RenderSystem.setShaderTexture(0, atlas);
    var b = Tessellator.getInstance().getBuffer();
    b.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
    for (int i = 0; i < s.length(); i++) {
      Glyph glyph = font.get(offset + (int) s.charAt(i));
      float l = x - 3 * k, r = l + 32 * k;
      int tile = glyph.index;
      float u = (tile % 32) / 32f,
          v = (tile / 32) * 64f / height,
          ue = u + 1 / 32f,
          ve = v + 64f / height;
      b.vertex(matrix, l, bottom, 0).texture(u, ve).color(color).next();
      b.vertex(matrix, r, bottom, 0).texture(ue, ve).color(color).next();
      b.vertex(matrix, r, top, 0).texture(ue, v).color(color).next();
      b.vertex(matrix, l, top, 0).texture(u, v).color(color).next();
      x += glyph.advance * k;
    }
    BufferRenderer.drawWithGlobalProgram(b.end());
    RenderSystem.disableBlend();
    return x;
  }
}
