# Contract demo hiện tại — 26/11/2026

Nguồn wire local: [api.yaml](../chat-service/src/main/resources/static/api.yaml),
[Chat JSON snapshot](../contracts/chat-service.openapi.json) và
[AI integration subset](../contracts/ai-service.openapi.json), sinh bởi
`scripts/export-chat-openapi.mjs` (Chat đọc trực tiếp YAML) và
`scripts/generate-contracts.mjs` (AI/fixtures). Quyết định đơn giản hóa mới nhất thay thế các
ví dụ response nhiều blocks/options trong tài liệu cũ.

- Mở phiên: `{chat_id,messages,config}`. Config chứa giới hạn ảnh/text.
- POST tin: `{chat_id,messages:[USER,SAMI]}`. Message có ID, sequence, role,
  created_at, text; tin khách có client ID/attachment khi có. Tin Sami luôn có
  draft object/null. Không tri-state, blocks, phase hoặc active_draft.
- GET: `{items,next_cursor,has_more}`, cùng message shape và ID. Mỗi trang theo
  thứ tự cũ→mới, cursor gắn đúng phiên. Đóng phiên trả 204.
- Hai draft đều có task_type, draft_id/version/status/missing_fields và trường
  nghiệp vụ tương ứng. Transfer dùng target_bank/target_account/beneficiary_name;
  topup dùng phone_number/provider_code/provider_name/fee/total_amount.
- ACTION chỉ sửa phiếu theo draft_id/version/changes, type tùy chọn EDIT_DRAFT.
  Không SELECT_OPTION, quick reply hoặc gợi ý lựa chọn/mệnh giá. Sửa form không gọi AI.
- Text/ảnh mới đều gọi Azure một lần. Image request AI chỉ có image_id,
  media_type và data_base64. Chat không giải mã QR hoặc fallback. Azure trả
  image.qr_status/qr_transfer; Chat kiểm kiểu, chuẩn hóa và lookup ngân hàng/tên.
- AI task_state chỉ chứa trạng thái field, không có giá trị phiếu, JWT, owner,
  danh bạ, tài khoản nguồn hoặc số dư. AI độc lập từng request.
- Retry cùng client_msg_id và payload replay kết quả DB. Payload khác trả
  IDEMPOTENCY_CONFLICT; lượt đang xử lý TURN_IN_PROGRESS; sửa version cũ
  STALE_DRAFT. Cả ba dùng HTTP 409. Sai chủ phiên trả 404.
- Lưu DB giữ JPA/Liquibase và bốn bảng hiện tại, hai transaction ngắn, khóa session
  và fencing attempt/base/version. Không mở transaction qua AI hoặc xóa dữ liệu cũ.

Happy case: “Chuyển mẹ tiền chợ” → “500k”; topup một lượt hoặc SĐT → mệnh giá;
ảnh QR có/không tiền, ảnh chữ chuyển tiền/nạp. Mốc cuối là phiếu kiểm tra.
Fund Transfer, MFA, nạp thực tế, FAQ và bàn giao ngoài phạm vi.

[Postman](../postman/README.md) giữ các happy case, retry/history và lỗi cơ bản.
[Remote Chat](remote-chat-integration.md) có wire contract riêng, không đổi theo
đợt đơn giản hóa local này.
