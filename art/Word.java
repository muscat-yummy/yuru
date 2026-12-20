import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;

public class Word {
  public static void main(String[] a) throws Exception {
    var img = new BufferedImage(1024, 512, BufferedImage.TYPE_INT_ARGB);
    var g = img.createGraphics();
    g.setRenderingHint(
        RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(
        RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    g.setFont(Font.createFont(Font.TRUETYPE_FONT, new File(a[0])).deriveFont(420f));
    g.setColor(Color.WHITE);
    g.drawString("Yuru", 24, 368);
    g.dispose();
    ImageIO.write(img, "png", new File("res/assets/yuru/word.png"));
  }
}
