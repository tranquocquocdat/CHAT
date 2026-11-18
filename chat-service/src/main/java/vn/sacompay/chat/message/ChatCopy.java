package vn.sacompay.chat.message;

import java.util.*;

/** Deterministic transfer copy; /understand never supplies customer-facing sentences. */
public final class ChatCopy {
    public static String local(String vi, String en) {
        return org.springframework.context.i18n.LocaleContextHolder.getLocale()
                        .getLanguage()
                        .equals("en")
                ? en
                : vi;
    }

    private static final Map<String, String> EN =
            Map.ofEntries(
                    Map.entry(
                            "DEMO-CLARIFY-CORRECTION",
                            "Which detail is incorrect: amount, bank, account number or recipient?"),
                    Map.entry("DEMO-ASK-REFERENCE", "Please enter the correct transfer reference."),
                    Map.entry("TB-08", "Which bank would you like to transfer to?"),
                    Map.entry(
                            "DEMO-ASK-ACCOUNT",
                            "Please provide the recipient account number or send a VietQR image."),
                    Map.entry("DEMO-ASK-AMOUNT", "How much would you like to transfer?"),
                    Map.entry(
                            "DEMO-SOURCE-UNAVAILABLE",
                            "Sami could not identify a source account. Please try again later."),
                    Map.entry(
                            "DEMO-CONTACT-NOT-FOUND",
                            "Sami could not find the recipient in your contacts. Enter a bank and account number or send VietQR."),
                    Map.entry(
                            "DEMO-LOOKUP-NOT-FOUND",
                            "Please check the bank and account number. Sami could not retrieve the official recipient name."),
                    Map.entry(
                            "DEMO-UNSUPPORTED-BANK",
                            "This bank is not supported by the demo. Please select Vietcombank or MB."),
                    Map.entry(
                            "DEMO-CHOOSE-VALUE",
                            "Several verified values match. Please select the value to use."),
                    Map.entry(
                            "TB-02", "Sami extracted the VietQR details. Please review the draft."),
                    Map.entry(
                            "TB-03",
                            "Sami found the recipient in your contacts. Please review the draft."),
                    Map.entry(
                            "TB-36",
                            "Sami has all required details. Please review the transfer draft."),
                    Map.entry("TB-26", "Sami updated the draft. Please review it."),
                    Map.entry(
                            "TB-30",
                            "Check the recipient and amount carefully. This demo does not transfer money."),
                    Map.entry(
                            "TB-31",
                            "The image and message contain different amounts. Please enter the amount again."),
                    Map.entry("TB-93", "Which recipient would you like to select?"),
                    Map.entry("TB-91", "Please clarify your request."),
                    Map.entry(
                            "TB-10",
                            "No transfer details were found. Enter a bank, account number and amount or send VietQR."),
                    Map.entry(
                            "TB-12",
                            "Sami could not read the image. Please try again or enter the details as text."),
                    Map.entry("TB-94", "Sami could not process the request. Please try again."),
                    Map.entry(
                            "TB-07",
                            "Please send a PNG or JPEG within the configured image limit."),
                    Map.entry(
                            "DEMO-IMAGE-DISABLED",
                            "Sami could not read the images after several attempts. Please enter the transfer details as text."),
                    Map.entry(
                            "TB-34", "The draft has been cancelled. You can start a new request."),
                    Map.entry(
                            "TB-17",
                            "The amount exceeds the demo transfer or daily limit. Please edit the amount."),
                    Map.entry(
                            "TB-18",
                            "The selected demo account has insufficient funds. Select another source or edit the amount."),
                    Map.entry(
                            "DEMO-MIN-AMOUNT",
                            "The amount is below the configured demo minimum. Please edit it."),
                    Map.entry(
                            "TB-NEW-SAFE",
                            "This demo recipient is flagged as risky. The draft has been closed. Please start a new request."),
                    Map.entry(
                            "TB-NEW-ACC-1",
                            "This recipient is not in your contacts. Please check the account number and official name."));
    private static final Map<String, String> COPY =
            Map.ofEntries(
                    Map.entry(
                            "DEMO-CLARIFY-CORRECTION",
                            "Quý khách muốn sửa số tiền, ngân hàng, số tài khoản hay người nhận?"),
                    Map.entry(
                            "DEMO-ASK-REFERENCE",
                            "Quý khách vui lòng nhập lại nội dung chuyển tiền đúng."),
                    Map.entry("TB-08", "Quý khách muốn chuyển tới ngân hàng nào?"),
                    Map.entry(
                            "DEMO-ASK-ACCOUNT",
                            "Quý khách vui lòng cung cấp số tài khoản người nhận hoặc gửi ảnh VietQR."),
                    Map.entry("DEMO-ASK-AMOUNT", "Quý khách muốn chuyển bao nhiêu?"),
                    Map.entry(
                            "DEMO-SOURCE-UNAVAILABLE",
                            "Sami chưa xác định được tài khoản nguồn. Quý khách vui lòng thử lại sau."),
                    Map.entry(
                            "DEMO-CONTACT-NOT-FOUND",
                            "Sami chưa tìm thấy người nhận phù hợp trong danh bạ. Quý khách có thể nhập ngân hàng và số tài khoản hoặc gửi ảnh VietQR."),
                    Map.entry(
                            "DEMO-LOOKUP-NOT-FOUND",
                            "Sami chưa tra được tên người nhận. Quý khách vui lòng kiểm tra lại ngân hàng và số tài khoản hoặc gửi ảnh VietQR khác."),
                    Map.entry(
                            "DEMO-UNSUPPORTED-BANK",
                            "Ngân hàng này chưa được hỗ trợ trong dữ liệu demo. Quý khách vui lòng nhập Vietcombank (VCB) hoặc MB."),
                    Map.entry(
                            "DEMO-CHOOSE-VALUE",
                            "Có nhiều giá trị phù hợp. Quý khách vui lòng chọn thông tin muốn dùng cho phiếu."),
                    Map.entry(
                            "TB-02",
                            "Sami đã lấy thông tin từ mã QR trong ảnh. Quý khách vui lòng kiểm tra thông tin trên phiếu."),
                    Map.entry(
                            "TB-03",
                            "Sami tìm thấy người nhận trong danh bạ của Quý khách. Quý khách vui lòng kiểm tra lại."),
                    Map.entry(
                            "TB-36",
                            "Sami đã ghi nhận đầy đủ thông tin. Quý khách vui lòng kiểm tra phiếu chuyển tiền bên dưới."),
                    Map.entry(
                            "TB-26",
                            "Sami đã cập nhật thông tin chuyển tiền. Quý khách vui lòng kiểm tra lại phiếu bên dưới."),
                    Map.entry(
                            "TB-30",
                            "Chỉ chuyển tiền khi Quý khách biết rõ người nhận và kiểm tra chính xác số tiền. Phiếu demo chưa thực hiện giao dịch."),
                    Map.entry(
                            "TB-31",
                            "Thông tin trong ảnh và trong tin nhắn khác nhau. Quý khách vui lòng nhập lại số tiền muốn chuyển."),
                    Map.entry("TB-93", "Quý khách muốn chuyển cho người nào?"),
                    Map.entry("TB-91", "Xin Quý khách vui lòng làm rõ lại yêu cầu."),
                    Map.entry(
                            "TB-10",
                            "Sami chưa tìm thấy thông tin chuyển tiền. Quý khách vui lòng nhắn ngân hàng, số tài khoản, số tiền hoặc gửi ảnh VietQR rõ nét."),
                    Map.entry(
                            "TB-12",
                            "Sami chưa đọc được ảnh lúc này. Quý khách vui lòng thử lại hoặc nhập thông tin bằng chữ."),
                    Map.entry(
                            "TB-94",
                            "Sami gặp sự cố khi xử lý yêu cầu. Quý khách vui lòng thử lại."),
                    Map.entry(
                            "TB-07",
                            "Quý khách vui lòng gửi ảnh PNG hoặc JPEG trong giới hạn dung lượng cấu hình."),
                    Map.entry(
                            "DEMO-IMAGE-DISABLED",
                            "Sami chưa đọc được ảnh sau nhiều lần thử. Quý khách vui lòng nhập thông tin chuyển tiền bằng chữ."),
                    Map.entry("TB-34", "Sami đã hủy phiếu. Quý khách có thể bắt đầu yêu cầu mới."),
                    Map.entry(
                            "TB-17",
                            "Số tiền vượt hạn mức mỗi lần hoặc trong ngày của demo. Quý khách vui lòng sửa số tiền."),
                    Map.entry(
                            "TB-18",
                            "Tài khoản nguồn demo không đủ số dư. Quý khách vui lòng đổi nguồn tiền hoặc sửa số tiền."),
                    Map.entry(
                            "DEMO-MIN-AMOUNT",
                            "Số tiền thấp hơn mức tối thiểu cấu hình demo. Quý khách vui lòng sửa số tiền."),
                    Map.entry(
                            "TB-NEW-SAFE",
                            "Tài khoản nhận demo được đánh dấu rủi ro. Sami đã đóng phiếu; Quý khách vui lòng bắt đầu yêu cầu mới."),
                    Map.entry(
                            "TB-NEW-ACC-1",
                            "Đây là tài khoản thụ hưởng mới, chưa có trong danh bạ. Quý khách vui lòng kiểm tra kỹ số tài khoản và tên người nhận."));

    public static Map<String, Object> text(String code) {
        return new LinkedHashMap<>(
                Map.of(
                        "type",
                        "text",
                        "tb_code",
                        code,
                        "content",
                        local(COPY.get(code), EN.get(code))));
    }

    public static Map<String, Object> notice(String code, String level) {
        return new LinkedHashMap<>(
                Map.of(
                        "type",
                        "notice",
                        "tb_code",
                        code,
                        "code",
                        code,
                        "level",
                        level,
                        "content",
                        local(COPY.get(code), EN.get(code))));
    }
}
