import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Arguments: directories for Noto CJK, Jost (Jost_400Regular.ttf and Jost_700Bold.ttf), and M PLUS
 * Rounded 1c.
 */
public class MakeAtlas {
  public static void main(String[] args) throws Exception {
    var chars = new TreeSet<Character>();
    for (int i = 32; i < 127; i++) chars.add((char) i);
    for (int i = 0x3041; i <= 0x30fe; i++) chars.add((char) i);
    for (char c : "☆★✓×…–›•　".toCharArray()) chars.add(c);
    try (var paths = Files.list(Path.of("src"))) {
      for (Path file : paths.toList())
        for (char c : Files.readString(file).toCharArray()) if (c >= 160) chars.add(c);
    }
    for (char c : Files.readString(Path.of("art/characters.txt")).toCharArray())
      if (c >= 160) chars.add(c);
    var base = Path.of("res/assets/yuru");
    var atlas =
        new BufferedImage(2048, ((chars.size() * 2 + 31) / 32) * 64, BufferedImage.TYPE_INT_ARGB);
    var g = atlas.createGraphics();
    g.scale(2, 2);
    g.setRenderingHint(
        RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(
        RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    g.setColor(Color.WHITE);
    int i = 0;
    try (var metrics = Files.newBufferedWriter(base.resolve("ui.txt"))) {
      metrics.write(atlas.getHeight() + "\n");
      for (String weight : new String[] {"Regular", "Bold"}) {
        Font font =
            Font.createFont(
                    Font.TRUETYPE_FONT, new File(args[2], "MPLUSRounded1c-" + weight + ".ttf"))
                .deriveFont(24f);
        Font fallback =
            Font.createFonts(new File(args[0] + "/NotoSansCJK-" + weight + ".ttc"))[0].deriveFont(
                24f);
        Font latin =
            Font.createFont(
                    Font.TRUETYPE_FONT,
                    new File(
                        args[1]
                            + "/Jost_"
                            + (weight.equals("Regular") ? "400Regular" : "700Bold")
                            + ".ttf"))
                .deriveFont(24f);
        for (char c : chars) {
          g.setFont(
              c < 127
                  ? latin
                  : font.canDisplay(c)
                      ? font
                      : fallback.canDisplay(c) ? fallback : new Font("Dialog", Font.PLAIN, 24));
          String s = String.valueOf(c);
          float width = (float) g.getFont().getStringBounds(s, g.getFontRenderContext()).getWidth();
          g.drawString(s, i % 32 * 32 + 3, i / 32 * 32 + 24);
          metrics.write((int) c + " " + i + " " + width + "\n");
          i++;
        }
      }
    }
    g.dispose();
    var out = new BufferedImage(atlas.getWidth(), atlas.getHeight(), BufferedImage.TYPE_BYTE_GRAY);
    out.getRaster().setRect(atlas.getAlphaRaster());
    ImageIO.write(out, "png", base.resolve("ui.png").toFile());
  }
}
