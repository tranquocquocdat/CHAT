package vn.sacompay.chat.message;

import vn.sacompay.chat.support.ChatProtocol;
import vn.sacompay.chat.support.NoticeCode;

import java.util.*;

/** Deterministic transfer copy; /understand never supplies customer-facing sentences. */
public final class ChatCopy {
    public static String local(String vi, String en) {
        return org.springframework.context.i18n.LocaleContextHolder.getLocale()
                        .getLanguage()
                        .equals(ChatProtocol.LANGUAGE_EN)
                ? en
                : vi;
    }

    private static final Map<String, String> EN =
            Map.ofEntries(
                    Map.entry(
                            NoticeCode.DEMO_CLARIFY_CORRECTION,
                            "Which detail is incorrect: amount, bank, account number or recipient?"),
                    Map.entry(
                            NoticeCode.DEMO_ASK_REFERENCE,
                            "Please enter the correct transfer reference."),
                    Map.entry(NoticeCode.TB_08, "Which bank would you like to transfer to?"),
                    Map.entry(
                            NoticeCode.DEMO_ASK_ACCOUNT,
                            "Please provide the recipient account number or send a VietQR image."),
                    Map.entry(NoticeCode.DEMO_ASK_AMOUNT, "How much would you like to transfer?"),
                    Map.entry(
                            NoticeCode.DEMO_SOURCE_UNAVAILABLE,
                            "Sami could not identify a source account. Please try again later."),
                    Map.entry(
                            NoticeCode.DEMO_CONTACT_NOT_FOUND,
                            "Sami could not find the recipient in your contacts. Enter a bank and account number or send VietQR."),
                    Map.entry(
                            NoticeCode.DEMO_LOOKUP_NOT_FOUND,
                            "Please check the bank and account number. Sami could not retrieve the official recipient name."),
                    Map.entry(
                            NoticeCode.DEMO_UNSUPPORTED_BANK,
                            "This bank is not supported by the demo. Please select Vietcombank or MB."),
                    Map.entry(
                            NoticeCode.DEMO_CHOOSE_VALUE,
                            "Several verified values match. Please select the value to use."),
                    Map.entry(
                            NoticeCode.TB_02,
                            "Sami extracted the VietQR details. Please review the draft."),
                    Map.entry(
                            NoticeCode.TB_03,
                            "Sami found the recipient in your contacts. Please review the draft."),
                    Map.entry(
                            NoticeCode.TB_36,
                            "Sami has all required details. Please review the transfer draft."),
                    Map.entry(NoticeCode.TB_26, "Sami updated the draft. Please review it."),
                    Map.entry(
                            NoticeCode.TB_31,
                            "The image and message contain different amounts. Please enter the amount again."),
                    Map.entry(NoticeCode.TB_93, "Which recipient would you like to select?"),
                    Map.entry(NoticeCode.TB_91, "Please clarify your request."),
                    Map.entry(
                            NoticeCode.TB_10,
                            "No transfer details were found. Enter a bank, account number and amount or send VietQR."),
                    Map.entry(
                            NoticeCode.TB_12,
                            "Sami could not read the image. Please try again or enter the details as text."),
                    Map.entry(
                            NoticeCode.TB_94,
                            "Sami could not process the request. Please try again."),
                    Map.entry(
                            NoticeCode.TB_07,
                            "Please send a PNG or JPEG within the configured image limit."),
                    Map.entry(
                            NoticeCode.DEMO_IMAGE_DISABLED,
                            "Sami could not read the images after several attempts. Please enter the transfer details as text."),
                    Map.entry(
                            NoticeCode.TB_34,
                            "The draft has been cancelled. You can start a new request."),
                    Map.entry(
                            NoticeCode.TB_17,
                            "The amount exceeds the demo transfer or daily limit. Please edit the amount."),
                    Map.entry(
                            NoticeCode.TB_18,
                            "The selected demo account has insufficient funds. Select another source or edit the amount."),
                    Map.entry(
                            NoticeCode.DEMO_MIN_AMOUNT,
                            "The amount is below the configured demo minimum. Please edit it."),
                    Map.entry(
                            NoticeCode.TB_NEW_SAFE,
                            "This demo recipient is flagged as risky. The draft has been closed. Please start a new request."),
                    Map.entry(
                            NoticeCode.TB_NEW_ACC_1,
                            "This recipient is not in your contacts. Please check the account number and official name."));
    private static final Map<String, String> COPY =
            Map.ofEntries(
                    Map.entry(
                            NoticeCode.DEMO_CLARIFY_CORRECTION,
                            "Quý khách muốn sửa số tiền, ngân hàng, số tài khoản hay người nhận?"),
                    Map.entry(
                            NoticeCode.DEMO_ASK_REFERENCE,
                            "Quý khách vui lòng nhập lại nội dung chuyển tiền đúng."),
                    Map.entry(NoticeCode.TB_08, "Quý khách muốn chuyển tới ngân hàng nào?"),
                    Map.entry(
                            NoticeCode.DEMO_ASK_ACCOUNT,
                            "Quý khách vui lòng cung cấp số tài khoản người nhận hoặc gửi ảnh VietQR."),
                    Map.entry(NoticeCode.DEMO_ASK_AMOUNT, "Quý khách muốn chuyển bao nhiêu?"),
                    Map.entry(
                            NoticeCode.DEMO_SOURCE_UNAVAILABLE,
                            "Sami chưa xác định được tài khoản nguồn. Quý khách vui lòng thử lại sau."),
                    Map.entry(
                            NoticeCode.DEMO_CONTACT_NOT_FOUND,
                            "Sami chưa tìm thấy người nhận phù hợp trong danh bạ. Quý khách có thể nhập ngân hàng và số tài khoản hoặc gửi ảnh VietQR."),
                    Map.entry(
                            NoticeCode.DEMO_LOOKUP_NOT_FOUND,
                            "Sami chưa tra được tên người nhận. Quý khách vui lòng kiểm tra lại ngân hàng và số tài khoản hoặc gửi ảnh VietQR khác."),
                    Map.entry(
                            NoticeCode.DEMO_UNSUPPORTED_BANK,
                            "Ngân hàng này chưa được hỗ trợ trong dữ liệu demo. Quý khách vui lòng nhập Vietcombank (VCB) hoặc MB."),
                    Map.entry(
                            NoticeCode.DEMO_CHOOSE_VALUE,
                            "Có nhiều giá trị phù hợp. Quý khách vui lòng chọn thông tin muốn dùng cho phiếu."),
                    Map.entry(
                            NoticeCode.TB_02,
                            "Sami đã lấy thông tin từ mã QR trong ảnh. Quý khách vui lòng kiểm tra thông tin trên phiếu."),
                    Map.entry(
                            NoticeCode.TB_03,
                            "Sami tìm thấy người nhận trong danh bạ của Quý khách. Quý khách vui lòng kiểm tra lại."),
                    Map.entry(
                            NoticeCode.TB_36,
                            "Sami đã ghi nhận đầy đủ thông tin. Quý khách vui lòng kiểm tra phiếu chuyển tiền bên dưới."),
                    Map.entry(
                            NoticeCode.TB_26,
                            "Sami đã cập nhật thông tin chuyển tiền. Quý khách vui lòng kiểm tra lại phiếu bên dưới."),
                    Map.entry(
                            NoticeCode.TB_31,
                            "Thông tin trong ảnh và trong tin nhắn khác nhau. Quý khách vui lòng nhập lại số tiền muốn chuyển."),
                    Map.entry(NoticeCode.TB_93, "Quý khách muốn chuyển cho người nào?"),
                    Map.entry(NoticeCode.TB_91, "Xin Quý khách vui lòng làm rõ lại yêu cầu."),
                    Map.entry(
                            NoticeCode.TB_10,
                            "Sami chưa tìm thấy thông tin chuyển tiền. Quý khách vui lòng nhắn ngân hàng, số tài khoản, số tiền hoặc gửi ảnh VietQR rõ nét."),
                    Map.entry(
                            NoticeCode.TB_12,
                            "Sami chưa đọc được ảnh lúc này. Quý khách vui lòng thử lại hoặc nhập thông tin bằng chữ."),
                    Map.entry(
                            NoticeCode.TB_94,
                            "Sami gặp sự cố khi xử lý yêu cầu. Quý khách vui lòng thử lại."),
                    Map.entry(
                            NoticeCode.TB_07,
                            "Quý khách vui lòng gửi ảnh PNG hoặc JPEG trong giới hạn dung lượng cấu hình."),
                    Map.entry(
                            NoticeCode.DEMO_IMAGE_DISABLED,
                            "Sami chưa đọc được ảnh sau nhiều lần thử. Quý khách vui lòng nhập thông tin chuyển tiền bằng chữ."),
                    Map.entry(
                            NoticeCode.TB_34,
                            "Sami đã hủy phiếu. Quý khách có thể bắt đầu yêu cầu mới."),
                    Map.entry(
                            NoticeCode.TB_17,
                            "Số tiền vượt hạn mức mỗi lần hoặc trong ngày của demo. Quý khách vui lòng sửa số tiền."),
                    Map.entry(
                            NoticeCode.TB_18,
                            "Tài khoản nguồn demo không đủ số dư. Quý khách vui lòng đổi nguồn tiền hoặc sửa số tiền."),
                    Map.entry(
                            NoticeCode.DEMO_MIN_AMOUNT,
                            "Số tiền thấp hơn mức tối thiểu cấu hình demo. Quý khách vui lòng sửa số tiền."),
                    Map.entry(
                            NoticeCode.TB_NEW_SAFE,
                            "Tài khoản nhận demo được đánh dấu rủi ro. Sami đã đóng phiếu; Quý khách vui lòng bắt đầu yêu cầu mới."),
                    Map.entry(
                            NoticeCode.TB_NEW_ACC_1,
                            "Đây là tài khoản thụ hưởng mới, chưa có trong danh bạ. Quý khách vui lòng kiểm tra kỹ số tài khoản và tên người nhận."));

    public static vn.sacompay.chat.api.dto.ChatBlock.Text text(String code) {
        return new vn.sacompay.chat.api.dto.ChatBlock.Text(
                local(COPY.get(code), EN.get(code)), code);
    }

    public static vn.sacompay.chat.api.dto.ChatBlock.Notice notice(String code, String level) {
        return new vn.sacompay.chat.api.dto.ChatBlock.Notice(
                local(COPY.get(code), EN.get(code)), code, code, level);
    }
}
