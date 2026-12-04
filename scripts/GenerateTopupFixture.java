import java.awt.Color;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

/** Synthetic printed-text fixture for mobile topup image understanding. */
class GenerateTopupFixture {
    public static void main(String[] args) throws Exception {
        var image = new BufferedImage(800, 260, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
        graphics.setColor(Color.BLACK);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 36));
        graphics.drawString("NAP DIEN THOAI", 35, 65);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 36));
        graphics.drawString("So dien thoai: 0981234567", 35, 135);
        graphics.drawString("Menh gia: 50.000 VND", 35, 205);
        graphics.dispose();
        for (String destination : args) {
            Path directory = Path.of(destination);
            Files.createDirectories(directory);
            ImageIO.write(image, "PNG", directory.resolve("topup-details.png").toFile());
        }
    }
}
