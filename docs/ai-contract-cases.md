# Đối chiếu contract AI và điều phối Chat — 08/12/2026

Nguồn: [API AI Service](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2524020838), phiên bản 10, registry intents.v8. Đây là review source, không phải xác nhận đã triển khai toàn bộ contract upstream.

## Enum và phạm vi

| Nhóm | Contract AI | Chat hiện tại |
|---|---|---|
| intent | transfer.domestic, mobile.topup, faq.answer, account.inquiry, handoff.agent, unknown | Chỉ bật transfer.domestic/mobile.topup/unknown qua registry |
| relation | new, continue, other | AiRelation NEW/CONTINUE/OTHER |
| change_type | fill, correction, new_recipient, cancel, none | AiChangeType tương ứng đủ 5 giá trị |
| image.status | OK, TIMEOUT, ERROR, NOT_A_DOCUMENT | AiImageStatus tương ứng đủ 4 giá trị; hiện ảnh khác OK giữ phiếu và hỏi gửi lại |
| image.qr_status | no_qr, qr_decoded, qr_invalid, qr_unreadable, qr_unsupported, qr_ambiguous, qr_processing_error | Chat chỉ dùng dữ liệu QR theo nhánh qr_decoded; không tự giải mã/fallback |
| status gửi trong task_state | PENDING_INPUT, PENDING_CONFIRM | Chỉ gửi phiếu đang mở; không nhầm với trạng thái kỹ thuật chat_turn |
| phase | NEED_BENEFICIARY, NEED_INFORMATION, NEED_SOURCE_ACCOUNT, NEED_CONFIRMATION | Chat hiện dùng NEED_INFORMATION/NEED_CONFIRMATION |
| fields.state | filled, verified, missing, error, user_entered | Context hiện dùng filled/missing |
| fields.source | qr, text, image, context, name_inquiry, user_entered, default | Giá trị bổ sung trong FULL dùng context |
| candidate.from | text, image | DTO typed nhận hai nguồn |
| language | vi, en | Theo header Mobile |
| history.role | user, assistant | Chỉ hai role này được gửi; không gửi role kết quả giao dịch |

## Quyết định theo trạng thái DB + AI

Các hàng đọc theo thứ tự, không xem riêng relation là lệnh nghiệp vụ.

| Điều kiện | Hành vi hiện tại |
|---|---|
| HTTP/JSON/correlation lỗi | Giữ phiếu, trả thông báo lỗi |
| safety.prompt_attack=true | Giữ phiếu, dừng xử lý lượt |
| Có ảnh và image.status khác OK | Giữ phiếu, hỏi gửi lại ảnh |
| Intent không có handler | Giữ phiếu, trả lời theo nhánh chưa hỗ trợ |
| cancel, không có phiếu mở | KEEP_DRAFT, báo không có phiếu |
| cancel, intent khác loại phiếu mở | KEEP_DRAFT, hỏi làm rõ |
| cancel, cùng loại phiếu mở | CANCEL_DRAFT |
| none, hoặc other và không đổi nghiệp vụ | KEEP_DRAFT |
| Đổi sang nghiệp vụ được hỗ trợ, có dữ liệu mới | CREATE_DRAFT; đóng phiếu trước sau khi tạo phiếu thay thế thành công |
| Chưa có phiếu, continue và không có dữ liệu mới | KEEP_DRAFT |
| Chưa có phiếu, có dữ liệu hợp lệ cho nghiệp vụ | CREATE_DRAFT |
| Cùng nghiệp vụ, new_recipient | CREATE_DRAFT |
| Cùng nghiệp vụ, new và không correction | CREATE_DRAFT |
| Cùng nghiệp vụ, continue/fill hoặc correction | UPDATE_DRAFT |

Sau mapping, processor nghiệp vụ vẫn quyết định missingFields, tra tên, mệnh giá, phí, số dư/hạn mức và PENDING_INPUT/PENDING_CONFIRM. AI không quyết định giao dịch được thực thi.

## Case chính

- “Chuyển tiền” → tạo phiếu; “500k” khi vừa hỏi tiền → bổ sung cùng phiếu.
- Phiếu 100.000đ, “tăng gấp đôi” → FULL cấp amount=100000 để AI có cơ sở đề xuất 200000; Chat áp quy tắc nghiệp vụ như trước.
- “Đổi số tiền thành 600k” → correction; “chuyển cho người khác” → new_recipient.
- “Hủy” → xử lý theo phiếu mở và intent; không tự hủy một phiếu khác loại.
- “Nạp điện thoại 50k” → mobile.topup; bổ sung “0901234567” → chuỗi giữ số 0 đầu. Chat kiểm mệnh giá/nhà mạng.
- Ảnh/QR mới → gửi ảnh gốc một lần; AI giải mã QR. Không decoder/fallback cục bộ.

## Các khoảng trống chưa mở rộng trong lần đổi default FULL

- Chưa có handler/API answer cho faq.answer/account.inquiry/handoff.agent và secondary/needs/faq_query.
- Chưa xử lý tham chiếu option_choice/source_account/amount_ref và objection từ AI; lựa chọn/sửa phiếu vẫn theo luồng typed hiện có.
- NOT_A_DOCUMENT kèm text: contract cho dùng text; code hiện vẫn dừng cả lượt ảnh. safety.location chưa phân nhánh text/image.
- Chưa đối chiếu recipient_name_on_image; chưa dùng payee typed từ AI để thay luồng đối sánh Bene hiện có.
- Thiếu provenance và mô tả ảnh lưu chuẩn nên FULL không gửi giá trị người nhận lấy từ danh bạ hoặc image_descriptions/rejected_candidates. Không mở thêm bảng/cột.
- Contract tham chiếu còn yêu cầu kiểm chứng lại evidence tại Chat; source tin tưởng dữ liệu typed upstream theo quyết định chủ dự án ngày 02/12, không khôi phục parser/OCR/evidence validation trong lần này.

## FULL và latency

Đã bỏ BASIC và cấu hình chọn mode. Chat luôn dùng ngữ cảnh đầy đủ có giới hạn; Mobile không truyền mode.

FULL chỉ gửi ngữ cảnh hữu ích hiện có: giá trị phiếu được phép, câu hỏi gần nhất và tối đa hai lượt trước; giới hạn đọc 20 dòng. Không dump DB, danh bạ, token, thẻ giao dịch hoặc Base64 ảnh cũ. Một lượt mới vẫn chỉ gọi understand một lần; replay không gọi AI.

Số đo 12 request trước khi đổi default: BASIC trung vị 3243 ms, FULL 2851.5 ms. Đây là payload FULL đang dùng, đổi default không thay nội dung của nó. Mẫu nhỏ, không warm-up, chưa đo ảnh hay chi phí DB: không khẳng định FULL luôn giảm latency. Xem [cấu hình và phép đo](ai-context-modes.md).
