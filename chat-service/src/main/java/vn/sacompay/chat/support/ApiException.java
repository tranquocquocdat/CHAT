package vn.sacompay.chat.support;

public class ApiException extends RuntimeException {
    public final int status;
    public final String code;
    public final boolean retryable;

    public ApiException(int status, String code, String message, boolean retryable) {
        super(message);
        this.status = status;
        this.code = code;
        this.retryable = retryable;
    }

    public static ApiException bad(String message) {
        return new ApiException(ErrorCode.BAD_REQUEST, ErrorCode.INVALID_REQUEST, message, false);
    }

    public static ApiException missing() {
        return new ApiException(
                ErrorCode.NOT_FOUND,
                ErrorCode.CHAT_NOT_FOUND,
                "Không tìm thấy phiên đang mở.",
                false);
    }

    public static ApiException pending() {
        return new ApiException(
                ErrorCode.CONFLICT,
                ErrorCode.TURN_IN_PROGRESS,
                "Lượt đang xử lý. Hãy thử lại cùng mã tin nhắn.",
                true);
    }

    public static ApiException stale() {
        return new ApiException(
                ErrorCode.CONFLICT,
                ErrorCode.STALE_DRAFT,
                "Phiếu đã thay đổi. Hãy tải phiên bản mới nhất trước khi sửa.",
                false);
    }
}
