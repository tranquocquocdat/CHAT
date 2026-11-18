package vn.sacompay.chat.media;

import vn.sacompay.chat.demo.Fixtures;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class VietQrDecoderTest {
    private final VietQrDecoder decoder = new VietQrDecoder(new Fixtures("legacy"));

    @Test
    void decodesRealDynamicFixtureAndPreservesInitialZero() throws Exception {
        assertThat(decoder.decode(fixture("vietqr-amount.png")))
                .contains(
                        new VietQrDecoder.Decoded(
                                "970436", "0123456789", 500000L, "TIEN CHO", true));
    }

    @Test
    void decodesStaticFixtureWithMissingAmount() throws Exception {
        var result = decoder.decode(fixture("vietqr-no-amount.png")).orElseThrow();
        assertThat(result.bank()).isEqualTo("970436");
        assertThat(result.account()).isEqualTo("0123456789");
        assertThat(result.amount()).isNull();
        assertThat(result.dynamic()).isFalse();
    }

    @Test
    void decodesVirtualAccountFromThePublicMockWithoutLosingItsPrefix() throws Exception {
        String bank = "0006546034", account = "0114V0888309634187";
        // TLV lengths include the bank and virtual account subfields (28), then merchant (58).
        String raw =
                "00020101021238580010A0000007270128"
                        + bank
                        + account
                        + "0208QRIBFTTA530370454065000005802VN6304";
        var decoded = new VietQrDecoder(new Fixtures()).decode(qr(checksum(raw)));
        assertThat(decoded).isPresent();
        var result = decoded.orElseThrow();
        assertThat(result.bank()).isEqualTo("546034");
        assertThat(result.account()).isEqualTo("V0888309634187");
        assertThat(result.amount()).isEqualTo(500000L);
    }

    @Test
    void rejectsCrcFailureAndUnrelatedQrFixtures() throws Exception {
        assertThat(decoder.decode(fixture("vietqr-invalid-crc.png"))).isEmpty();
        assertThat(decoder.decode(fixture("unrelated-qr.png"))).isEmpty();
        assertThat(decoder.decode("not an image".getBytes(StandardCharsets.UTF_8))).isEmpty();
    }

    @Test
    void rejectsDuplicateTagsEvenWithValidChecksum() throws Exception {
        assertThat(decoder.decode(qr(payload("53037045303704")))).isEmpty();
        assertThat(decoder.decode(qr(payload("54065000005406600000")))).isEmpty();
    }

    @Test
    void rejectsWrongPaymentNetworkServiceCurrencyCountryAndUnsupportedBank() throws Exception {
        String valid = payload("53037045406500000");
        for (String invalid :
                new String[] {
                    valid.replace("A000000727", "A000000728"),
                    valid.replace("QRIBFTTA", "QRIBFTTC"),
                    valid.replace("5303704", "5303840"),
                    valid.replace("5802VN", "5802US"),
                    valid.replace("970436", "970499"),
                    valid.replace("01100123456789", "0110012345678!")
                })
            assertThat(decoder.decode(qr(checksum(invalid.substring(0, invalid.length() - 4)))))
                    .isEmpty();
    }

    @Test
    void rejectsMalformedLengthsFractionalZeroAndExcessiveAmounts() throws Exception {
        assertThat(decoder.decode(qr(checksum("00020101021238990010A0000007276304")))).isEmpty();
        for (String amount : new String[] {"0", "-1", "500.5", "1000000000000"}) {
            String amountTag = "54" + String.format(Locale.ROOT, "%02d", amount.length()) + amount;
            assertThat(decoder.decode(qr(payload("5303704" + amountTag)))).isEmpty();
        }
    }

    private static byte[] fixture(String name) throws Exception {
        return Files.readAllBytes(Path.of("..", "contracts", "fixtures", "vietqr", name));
    }

    private static String payload(String fields) {
        return checksum(
                "00020101021238540010A00000072701240006970436011001234567890208QRIBFTTA"
                        + fields
                        + "5802VN62120808TIEN CHO6304");
    }

    private static String checksum(String bodyWithCrcHeader) {
        int crc = 0xffff;
        for (byte value : bodyWithCrcHeader.getBytes(StandardCharsets.UTF_8)) {
            crc ^= (value & 0xff) << 8;
            for (int bit = 0; bit < 8; bit++)
                crc = (crc & 0x8000) != 0 ? (crc << 1) ^ 0x1021 : crc << 1;
            crc &= 0xffff;
        }
        return bodyWithCrcHeader + String.format(Locale.ROOT, "%04X", crc);
    }

    private static byte[] qr(String text) throws Exception {
        var matrix = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 480, 480);
        var out = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", out);
        return out.toByteArray();
    }
}
