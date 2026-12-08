import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.qrcode.QRCodeWriter;

import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.Map;

import javax.imageio.ImageIO;

/** Run with Java 21 and the ZXing core jar on the classpath. All account data is fake. */
public class GenerateVietQr {
    static String tlv(String tag, String value) {
        return tag + "%02d".formatted(value.length()) + value;
    }

    static String crc(String data) {
        int value = 0xffff;
        for (byte b : data.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
            value ^= (b & 0xff) << 8;
            for (int bit = 0; bit < 8; bit++) {
                value = ((value << 1) ^ ((value & 0x8000) != 0 ? 0x1021 : 0)) & 0xffff;
            }
        }
        return "%04X".formatted(value);
    }

    static String payload(boolean withAmount) {
        String beneficiary = tlv("00", "970436") + tlv("01", "0123456789");
        String merchant = tlv("00", "A000000727") + tlv("01", beneficiary) + tlv("02", "QRIBFTTA");
        String raw =
                tlv("00", "01")
                        + tlv("01", withAmount ? "12" : "11")
                        + tlv("38", merchant)
                        + tlv("53", "704")
                        + (withAmount ? tlv("54", "500000") : "")
                        + tlv("58", "VN")
                        + tlv("62", tlv("08", "TIEN CHO"))
                        + "6304";
        return raw + crc(raw);
    }

    static void write(Path dir, String name, String content) throws Exception {
        Files.createDirectories(dir);
        var matrix =
                new QRCodeWriter()
                        .encode(
                                content,
                                BarcodeFormat.QR_CODE,
                                520,
                                520,
                                Map.of(EncodeHintType.MARGIN, 4));
        var image = new BufferedImage(520, 520, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 520; y++) {
            for (int x = 0; x < 520; x++) {
                image.setRGB(x, y, matrix.get(x, y) ? 0x122b3e : 0xffffff);
            }
        }
        ImageIO.write(image, "PNG", dir.resolve(name + ".png").toFile());
        Files.writeString(dir.resolve(name + ".txt"), content + "\n");
    }

    public static void main(String[] args) throws Exception {
        for (String destination : args) {
            var dir = Path.of(destination);
            write(dir, "vietqr-amount", payload(true));
            write(dir, "vietqr-no-amount", payload(false));
            String good = payload(true);
            write(dir, "vietqr-invalid-crc", good.substring(0, good.length() - 4) + "0000");
            write(dir, "unrelated-qr", "https://example.com/sami-demo");
        }
        System.out.println("Generated real QR PNG fixtures with matching fake lookup accounts.");
    }
}
