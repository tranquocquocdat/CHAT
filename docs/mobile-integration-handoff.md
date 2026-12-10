# Bàn giao tích hợp Mobile – Chat Service

- [SRS MOBILE](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2552037508/SRS+MOBILE): request/response theo màn hình, header, điều hướng, sửa phiếu, kết quả và lịch sử/retry.
- [Mã lỗi Chat Service](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2484535456): SRS chỉ dẫn link, không lặp bảng mã lỗi.
- Nguồn contract: `sacompay-chat-service/src/main/resources/static/api.yaml`.
- Swagger: `{chatBaseUrl}/swagger-ui/index.html`; spec: `{chatBaseUrl}/api.yaml`.

## Đồng bộ kết quả giao dịch

Mobile thực thi chuyển/nạp và MFA tại dịch vụ nghiệp vụ. Khi có kết quả cuối, gọi
`POST /sami/v1/chats/{chatId}/drafts/{draftId}/result`:

```json
{
  "requestId": "12a69ad0-5693-4f4c-b42b-e0302e36e743",
  "executedVersion": 2,
  "transactionId": "TXN123",
  "status": "SUCCEEDED",
  "completedAt": "2026-12-09T14:00:00+07:00"
}
```

- Bắt buộc: requestId UUID chuẩn viết thường, executedVersion dương, transactionId, status SUCCEEDED/FAILED. completedAt tùy chọn, ISO 8601 hoặc null.
- Chat không gọi AI hoặc Transaction Service. Số tiền/người nhận lấy từ snapshot phiếu đã thực thi; không gửi lại trong body result.
- Response 200 có một tin đã lưu với role TRANSFER_SYSTEM hoặc TOPUP_SYSTEM. Render text và transaction; 200 là đồng bộ thành công, transaction.status là kết quả nghiệp vụ.
- Merge theo messageId, không cần GET messages lại sau POST result 200. Lịch sử vẫn trả cùng tin kết quả.
- Retry giữ nguyên URL, requestId và toàn bộ body. Không thực thi lại giao dịch tài chính. Giao dịch đã liên kết không tạo thêm tin hoặc đổi trạng thái cuối.
- Kết quả phiếu cũ không ghi đè phiếu mới; phiên đã đóng nhận result mà không mở lại.
- Xem chi tiết: Mobile gọi API của Transaction Service bằng transactionId; contract chi tiết sẽ bổ sung sau.

PATCH sửa phiếu vẫn nhận requestId/version/changes trong body, không gọi AI và không tạo tin USER.
X-TraceId không thay khóa chống trùng. Danh tính/ngôn ngữ lấy từ common context của SacomPay.
