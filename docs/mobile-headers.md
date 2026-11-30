# Header chuẩn Mobile–Chat

Áp dụng cho `/sami/v1/...`. Nguồn chuẩn là `static/api.yaml` trong Chat Service.

```http
Authorization: Bearer {{AccessToken}}
Signature: {{Signature}}
X-RequestTime: {{X-RequestTime}}
Content-Type: application/json
X-DeviceId: {{X-DeviceId}}
X-TraceId: {{X-TraceId}}
X-Nonce: {{X-Nonce}}
X-AppVersion: {{X-AppVersion}}
X-Device-Platform: {{X-Device-Platform}}
X-LanguageCode: {{X-LanguageCode}}
X-Forwarded-For: {{X-Forwarded-For}}
User-Agent: {{User-Agent}}
```

`RequestContextFilter` đọc metadata một lần và dựng `RequestContext` typed trên
request. Không lưu header vào lịch sử/phiếu/replay hoặc chuyển nguyên context
sang AI. Authorization do lớp xác thực xử lý, không dùng thiết bị/IP thay chủ phiên.

- `X-LanguageCode` là nguồn ngôn ngữ duy nhất: `vi`/`en`, nhận `vi-VN`/`en-US`
  rồi chuẩn hóa; thiếu mặc định `vi`, không hỗ trợ trả 400 `INVALID_REQUEST`.
  LocaleResolver và DTO nội bộ dùng cùng giá trị; AI vẫn nhận field `language`
  trong contract riêng. Body `language` deprecated, được nhận nhưng bỏ qua.
  `Accept-Language` không ghi đè. Một số câu hỏi nghiệp vụ còn hardcode tiếng Việt,
  chưa cam kết mọi câu trả lời đều được dịch khi chọn `en`.
- `X-TraceId` được echo ở response header; server hiện sinh UUID nếu thiếu.
- RequestTime, DeviceId, Nonce, AppVersion, Device-Platform là metadata. Bản triển
  khai hiện dùng ISO-8601 UTC; chuẩn ký và danh mục nền tảng cần xác nhận.
- `Signature` hiện chỉ kiểm sự hiện diện nếu bật chế độ yêu cầu metadata; context
  không giữ giá trị chữ ký. Chưa kiểm mật mã, timestamp window hay kho nonce.
- `X-Forwarded-For` chỉ là metadata IP chưa tin cậy; chưa cấu hình trusted proxy.
  React không tự gán IP/User-Agent; trình duyệt đặt User-Agent, Vite proxy bật xfwd.
  Postman có hai biến này với giá trị minh họa.
- `Content-Type: application/json` cho JSON body; GET/DELETE không cần body.

## Yêu cầu kiểm tra header và hiện trạng triển khai

`chat.headers.require-metadata` / `CHAT_REQUIRE_METADATA_HEADERS` mặc định `false`
trong cấu hình hiện tại. Bật `true` yêu cầu Signature, X-RequestTime, X-DeviceId,
X-TraceId, X-Nonce, X-AppVersion, X-Device-Platform và X-LanguageCode; thiếu trả 400.
Authorization vẫn luôn bắt buộc. User-Agent/X-Forwarded-For do tầng transport cung
cấp, không bắt client tự khai. Các header được giới hạn độ dài theo OpenAPI.

Mobile cần dùng AccessToken do hệ thống xác thực cấp và chữ ký do signer hợp lệ
tính toán. Xác minh token, thuật toán/key/canonical string ký, cửa sổ thời gian,
kiểm nonce và danh sách proxy tin cậy chưa tích hợp hoàn chỉnh; kiểm đủ header không thay
thế các kiểm tra này. Không gửi credential hoặc metadata thiết bị/IP sang AI.

## Body và retry

```json
{
  "clientMessageId": "f471da42-c9a7-43cc-9d22-3dcf9b18dd01",
  "type": "TEXT",
  "text": "Nạp 50k cho 0981234567"
}
```

Tin mới dùng UUID mới. Retry giữ nguyên clientMessageId và JSON body, nhưng tạo lại
X-RequestTime, X-TraceId, X-Nonce. Signature thật phải tính lại bởi signer nền tảng;
script hiện tại chưa ký request. Hash chống trùng chỉ dùng body gốc, không chứa header.
Replay trả kết quả cũ kể cả khi header ngôn ngữ đổi.

Sử dụng collection ChatPay/Nạp điện thoại với environment của môi trường tích hợp.
Điền base URL, AccessToken và metadata được cấp. Timestamp/trace/nonce tự tạo ở
pre-request; Signature phải do signer chuẩn tính lại. Key/token thật chỉ để trong
environment private bị ignore. Contract AI và các dịch vụ nghiệp vụ giữ riêng.
