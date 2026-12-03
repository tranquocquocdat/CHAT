# Bàn giao tích hợp Mobile – Chat Service

Hai tài liệu tích hợp đã đối chiếu với OpenAPI/source ngày 03/12/2026:

- [SRS MOBILE](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2552037508/SRS+MOBILE), phiên bản 44: request/response cho 14 màn, 6 API, header, định danh, lựa chọn, sửa phiếu, kết quả và lịch sử/retry; ví dụ tích hợp production không có cờ mô phỏng.
- [Mã lỗi Chat Service](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2484535456), phiên bản 7: 19 mã đang dùng, cấu trúc lỗi và cách Mobile xử lý. SRS chỉ dẫn link đến bảng này.

Contract thực thi: `sacompay-chat-service/src/main/resources/static/api.yaml`.
Swagger: `{chatBaseUrl}/swagger-ui/index.html`; spec: `{chatBaseUrl}/api.yaml`.

## Điểm cần thống nhất trước tích hợp

- Hai API PATCH sửa phiếu và POST result hiện vẫn nhận `requestId` trong body. Yêu cầu chuyển sang header chưa được thực thi; không bỏ field này chỉ dựa trên `X-TraceId`.
- AccessToken cung cấp `customerId`; các quy tắc ký Signature, timestamp, nonce và trusted proxy phải thống nhất với nền tảng.
- Thực thi chuyển/nạp và MFA dùng dịch vụ nghiệp vụ riêng. Chat chỉ xác minh kết quả theo `transactionId`; adapter tra cứu kết quả chính thức cần được cấu hình.

## Kiểm tra tài liệu

- 33 mẫu JSON hợp lệ theo schema OpenAPI.
- Giữ nguyên 16 hình minh họa, sửa hai cột tích hợp của 14 màn, bao gồm TXN-01.
- Bảng lỗi khớp 19 mã được source sử dụng; không liệt kê mã mẫu hóa đơn/OTP/ví hoặc `ADMIN_LOCK` minh họa.
- SRS không còn mẫu ACTION sửa phiếu, response USER có hai ID, `retryable` hoặc bảng mã lỗi trùng lặp.

`TransactionReceipt.simulated` vẫn là field tùy chọn trong OpenAPI/source runtime phục vụ kiểm thử; bỏ khỏi ví dụ production không đồng nghĩa đã xóa field hoặc nhánh mô phỏng khỏi code. Cần tắt mô phỏng và dùng adapter kết quả chính thức khi triển khai production.
