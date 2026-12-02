# Exception nghiệp vụ

Service ném exception; `ApiErrors` tự chuyển thành response OpenAPI `ErrorResponse`.

```java
import io.marketplace.services.chat.common.exception.ForbiddenException;

if (IdentityConstant.ADMIN_LOCK.equals(customerProfile.lockType())) {
    throw new ForbiddenException(IdentityConstant.ADMIN_LOCK, "", true);
}
```

Kết quả HTTP **403**:

```json
{"errors":[{"code":"<giá trị IdentityConstant.ADMIN_LOCK>","message":"","showMessage":true}]}
```

Ba tham số là `(code, message, showMessage)`. Message rỗng được giữ nguyên;
muốn trả câu thông báo thì truyền text từ `MessageService`. HTTP status không
quyết định lại `showMessage` của exception nghiệp vụ.

| Exception | HTTP |
|---|---|
| `BadRequestException` | 400 |
| `UnauthorizedException` | 401 |
| `ForbiddenException` | 403 |
| `NotFoundException` | 404 |
| `ConflictException` | 409 |
| `UnprocessableEntityException` | 422 |
| `InternalServerErrorException` | 500 |
| `ServiceUnavailableException` | 503 |

Các lớp thuộc `vn.sacompay.chat.exception`, kế thừa `BusinessException`.
Trường hợp khác dùng `BusinessException(status, code, message, showMessage)`.
Lỗi kỹ thuật không dự kiến được ghi log và trả `002.S00.500.00`,
`Internal Server Error.`, `showMessage: false`.

`ApiException` cũ vẫn tương thích: boolean thứ tư của constructor cũ là
`retryable`, không phải `showMessage`. Code mới dùng các exception ở bảng trên.
Khi chuyển vào starter SacomPay thật, thay package exception và handler bằng
starter tương ứng; contract JSON với Mobile giữ nguyên.
