import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;

import javax.imageio.ImageIO;

/** Deterministic synthetic fixture, not a general OCR implementation. */
class GenerateOcrFixture {
    public static void main(String[] args) throws Exception {
        var image = new BufferedImage(640, 260, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 640, 260);
        g.setColor(Color.BLACK);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 32));
        g.drawString("DEMO TRANSFER DETAILS", 30, 50);
        g.drawString("VCB", 30, 105);
        g.drawString("STK 0123456789", 30, 160);
        g.drawString("500k", 30, 215);
        g.dispose();
        for (String destination : args) {
            Path dir = Path.of(destination);
            Files.createDirectories(dir);
            ImageIO.write(image, "PNG", dir.resolve("transfer-details.png").toFile());
        }
    }
}
