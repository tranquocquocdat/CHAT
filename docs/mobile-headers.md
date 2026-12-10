# Header chuẩn Mobile–Chat

## Response lỗi

HTTP status giữ nguyên theo lỗi. Body dùng một cấu trúc chung:

```json
{
  "errors": [
    {
      "code": "002.S00.500.00",
      "message": "Internal Server Error.",
      "showMessage": false
    }
  ]
}
```

Mobile chỉ hiển thị `message` khi `showMessage = true`; nếu false thì hiển thị
thông báo chung của ứng dụng. Điều hướng dựa vào HTTP status và `errors[].code`,
không so chuỗi message. Không còn `code`, `message`, `retryable` ở cấp ngoài.
Code trả ra là mã số; tên constant chỉ dùng trong source và bảng mô tả.
Xem [bảng mã EN/VIE](error-codes.md). Retry cơ bản: HTTP 408/429/5xx hoặc
`013.S01.409.02` (TURN_IN_PROGRESS). Result chỉ nhận trạng thái cuối SUCCEEDED/FAILED; chưa có kết quả cuối thì chưa gọi result.

## Request header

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
  Lời chào khi POST mở phiên lấy đúng một ngôn ngữ từ header này: `vi`/`vi-VN`
  trả “Xin chào!”, `en`/`en-US` trả “Hello!”. Không ghép cả hai ngôn ngữ và không
  fallback theo ngôn ngữ máy chủ. Lời chào được lưu theo ngôn ngữ lúc mở phiên;
  đọc lịch sử với header khác không dịch lại tin đã lưu.
- `X-TraceId` được echo ở response header; server hiện sinh UUID nếu thiếu.
- RequestTime, DeviceId, Nonce, AppVersion, Device-Platform là metadata. Bản triển
  khai hiện dùng ISO-8601 UTC; chuẩn ký và danh mục nền tảng cần xác nhận.
- `Signature` hiện chỉ kiểm sự hiện diện nếu bật chế độ yêu cầu metadata; context
  không giữ giá trị chữ ký. Chưa kiểm mật mã, timestamp window hay kho nonce.
- `X-Forwarded-For` chỉ là metadata IP chưa tin cậy; chưa cấu hình trusted proxy.
  React không tự gán IP/User-Agent; trình duyệt đặt User-Agent, Vite proxy bật xfwd.
  Postman có hai biến này với giá trị minh họa.
- `Content-Type: application/json` cho JSON body; GET/DELETE không cần body.

## Context và trách nhiệm của SacomPay common

SacomPay common/gateway xử lý AccessToken, chữ ký và các kiểm tra nền tảng.
Chat không có JWT decoder, issuer/JWK/audience hay cấu hình chat.security riêng.
Service lấy customerId, userName và ngôn ngữ qua ContextUtils; không dùng danh tính
trong body/header tự khai để xác định chủ phiên.

Bản độc lập dùng MOCK_CUSTOMER_ID và MOCK_USER_NAME tại ChatProtocol khi chưa có
context. Khi tích hợp, nối hai hàm ContextUtils.customerId()/userName() với common
hoặc truyền RequestContext nội bộ từ middleware đã xác thực. Không cần sửa nghiệp vụ.
RequestContextFilter chỉ lấy metadata/ngôn ngữ, quản lý context trong vòng đời request
và khôi phục context có sẵn khi kết thúc. Metadata bắt buộc điều khiển bằng
chat.headers.require-metadata; việc kiểm đủ header không thay thế xác thực của common.
Chạy bản độc lập không cần Authorization; header Authorization chuẩn giữ cho tích hợp.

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
