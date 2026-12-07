# Exception nghiệp vụ

Service ném exception; `ApiExceptionHandler` tự chuyển thành response OpenAPI `ErrorResponse`.
Mã lỗi, exception, handler và factory `ErrorResponses` nằm chung trong `common/exception`.
Factory dùng chung cho servlet filter và handler; không có controller lỗi riêng.

```java
import io.marketplace.services.chat.common.exception.ForbiddenException;

if (IdentityConstant.ADMIN_LOCK.equals(customerProfile.lockType())) {
    throw new ForbiddenException(IdentityConstant.ADMIN_LOCK, "", true);
}
```

Kết quả HTTP **403**:

```json
{"errors":[{"code":"013.S01.403.01","message":"","showMessage":true}]}
```

Ba tham số là `(code, message, showMessage)`. Message rỗng được giữ nguyên;
muốn trả câu thông báo thì truyền text từ `MessageService`. HTTP status không
quyết định lại `showMessage` của exception nghiệp vụ.

Constant phải có giá trị mã số, ví dụ `ErrorCode.ADMIN_LOCK = "013.S01.403.01"`.
Tên constant không được dùng làm giá trị `errors[].code`. Có thể dùng
`throw new ForbiddenException(ErrorCode.ADMIN_LOCK, "", true);`.
Đây là ví dụ ném lỗi; chưa thêm nghiệp vụ tra trạng thái khóa khách hàng.
Xem [bảng mã EN/VIE](error-codes.md).

| Exception | HTTP |
|---|---|
| `BadRequestException` | 400 |
| `UnauthorizedException` | 401 |
| `ForbiddenException` | 403 |
| `NotFoundException` | 404 |
| `ConflictException` | 409 |
| `ServiceUnavailableException` | 503 |

Các lớp thuộc `vn.sacompay.chat.exception`, kế thừa `BusinessException`.
Trường hợp khác dùng `BusinessException(status, code, message, showMessage)`.
Lỗi kỹ thuật không dự kiến được ghi log và trả `002.S00.500.00`,
`Internal Server Error.`, `showMessage: false`.

`ApiException` cũ vẫn tương thích: boolean thứ tư của constructor cũ là
`retryable`, không phải `showMessage`. Code mới dùng các exception ở bảng trên.
Khi chuyển vào starter SacomPay thật, thay package exception và handler bằng
starter tương ứng; contract JSON với Mobile giữ nguyên.
