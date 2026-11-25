package vn.sacompay.chat.media;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.multi.qrcode.QRCodeMultiReader;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.support.ChatProtocol;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

@Component
@Slf4j
public class VietQrDecoder {
    private static final int MAX_DIMENSION = ChatProtocol.IMAGE_MAX_DIMENSION;
    private static final long MAX_PIXELS = ChatProtocol.IMAGE_MAX_PIXELS;
    private final Fixtures fixtures;

    @Value("${chat.amount-limit:999999999999}")
    private long amountLimit = 999_999_999_999L;

    public record Decoded(
            String bank, String account, Long amount, String reference, boolean dynamic) {}

    public VietQrDecoder(Fixtures fixtures) {
        this.fixtures = fixtures;
    }

    public Optional<Decoded> decode(byte[] image) {
        if (image == null || image.length == 0) return Optional.empty();
        // Inspect metadata before allocating a decoded raster; never use ImageIO's disk cache.
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(image))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) return Optional.empty();
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width <= 0
                        || height <= 0
                        || width > MAX_DIMENSION
                        || height > MAX_DIMENSION
                        || (long) width * height > MAX_PIXELS) return Optional.empty();
                var raster = reader.read(0);
                var bitmap =
                        new BinaryBitmap(
                                new HybridBinarizer(new BufferedImageLuminanceSource(raster)));
                Result[] results =
                        new QRCodeMultiReader()
                                .decodeMultiple(bitmap, Map.of(DecodeHintType.TRY_HARDER, true));
                // More than one code is ambiguous; never choose a recipient by decoder order.
                return results.length == 1 ? parse(results[0].getText()) : Optional.empty();
            } finally {
                reader.dispose();
            }
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private Optional<Decoded> parse(String payload) {
        try {
            if (payload == null
                    || payload.length() > 4096
                    || !payload.matches("(?s).*6304[0-9A-Fa-f]{4}$")) return Optional.empty();
            var root = tlv(payload);
            if (!"01".equals(root.get("00"))
                    || !"704".equals(root.get("53"))
                    || !"VN".equals(root.get("58"))) return Optional.empty();
            String initiation = root.get("01");
            if (!"11".equals(initiation) && !"12".equals(initiation)) return Optional.empty();
            String expectedCrc =
                    String.format(
                            java.util.Locale.ROOT,
                            "%04X",
                            crc16(payload.substring(0, payload.length() - 4)));
            if (!expectedCrc.equalsIgnoreCase(root.get("63"))) return Optional.empty();
            Map<String, String> payment = tlv(required(root, "38"));
            if (!"A000000727".equals(payment.get("00")) || !"QRIBFTTA".equals(payment.get("02")))
                return Optional.empty();
            Map<String, String> beneficiary = tlv(required(payment, "01"));
            String bank = required(beneficiary, "00"), account = required(beneficiary, "01");
            if (!bank.matches("[0-9]{6}")
                    || fixtures.bankName(bank) == null
                    || !account.matches("(?=.*[0-9])[A-Za-z0-9]{1,34}")) return Optional.empty();
            Long amount = null;
            if (root.containsKey("54")) {
                String value = root.get("54");
                if (!value.matches("[0-9]{1,15}")) return Optional.empty();
                amount = Long.parseLong(value);
                if (amount <= 0 || amount > amountLimit) return Optional.empty();
            }
            String reference = root.containsKey("62") ? tlv(root.get("62")).get("08") : null;
            return Optional.of(
                    new Decoded(bank, account, amount, reference, "12".equals(initiation)));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    private static String required(Map<String, String> fields, String key) {
        String value = fields.get(key);
        if (value == null) throw new IllegalArgumentException("Required VietQR field absent");
        return value;
    }

    private static Map<String, String> tlv(String text) {
        Map<String, String> fields = new HashMap<>();
        for (int offset = 0; offset < text.length(); ) {
            if (text.length() - offset < 4) throw new IllegalArgumentException("Incomplete TLV");
            String tag = text.substring(offset, offset + 2),
                    length = text.substring(offset + 2, offset + 4);
            if (!tag.matches("[0-9]{2}") || !length.matches("[0-9]{2}"))
                throw new IllegalArgumentException("Invalid TLV header");
            int size = Integer.parseInt(length), start = offset + 4, end = start + size;
            if (size == 0
                    || end > text.length()
                    || fields.putIfAbsent(tag, text.substring(start, end)) != null)
                throw new IllegalArgumentException("Invalid or duplicate TLV");
            offset = end;
        }
        return fields;
    }

    private static int crc16(String payload) {
        int crc = 0xffff;
        for (byte value : payload.getBytes(StandardCharsets.UTF_8)) {
            crc ^= (value & 0xff) << 8;
            for (int bit = 0; bit < 8; bit++)
                crc = (crc & 0x8000) == 0 ? crc << 1 : (crc << 1) ^ 0x1021;
            crc &= 0xffff;
        }
        return crc;
    }
}
