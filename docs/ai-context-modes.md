# Ngữ cảnh Chat → AI

Tải lịch sử được tách thành bean [ConversationHistoryService](conversation-history-service.md), không dùng Spring AI Memory.

Chat luôn gửi ngữ cảnh đầy đủ có giới hạn (trước đây gọi là FULL). Không còn BASIC, context-mode hay AI_CONTEXT_MODE; không cần cấu hình chọn mode trong YAML. Nếu môi trường cũ còn khai báo các giá trị này, có thể xóa đi.

| Dữ liệu | Hành vi hiện tại |
|---|---|
| Text/ảnh mới, ID truy vết, ngôn ngữ, intent được bật | Gửi mỗi lượt mới |
| Loại phiếu, version, status, phase, ô thiếu, câu hỏi trước | Gửi khi còn phiếu mở |
| Giá trị amount/reference/phone_number | Gửi khi có; amount là số nguyên, các field khác là chuỗi; source=context |
| Ngân hàng/STK/tên người nhận lưu sẵn | Chỉ trạng thái vì chưa lưu provenance để phân biệt danh bạ và khách nhập |
| Lịch sử | Tối đa 2 lượt USER và tin SAMI xen giữa, cũ → mới; đọc tối đa 20 dòng; không lặp tin đang xử lý |
| Lựa chọn mệnh giá | Gửi index/label/ref từ amountOptions khi chưa có amount |

Vẫn một POST /internal/ai/v1/understand cho mỗi lượt mới. Retry COMPLETE trả replay trước khi đọc ngữ cảnh/gọi AI. Không giữ transaction DB qua HTTP. Không đổi contract Mobile hoặc schema bốn bảng.

Không gửi nguyên entity, JWT, customerId, danh bạ, số dư, tài khoản nguồn hoặc thẻ kết quả giao dịch. Tin USER trước đó là text khách đã gửi; tin SAMI có phiếu dùng draft_summary gồm task/version/status/amount/missing. Câu hỏi hiện tại che thông tin người nhận từ phiếu. Không gửi lại Base64 ảnh cũ.

Chưa lưu chuẩn image_descriptions/rejected_candidates/summary từ summarize hoặc alias tài khoản nguồn: không bịa dữ liệu này. Ngữ cảnh đầy đủ không tự bật Q&A/handoff hay chọn tài khoản bằng AI.

Nguồn: [API AI Service](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2524020838), phiên bản 10. Chi tiết enum/case và khoảng trống: [đối chiếu contract](ai-contract-cases.md).

## Kết quả đo trước khi bỏ BASIC

Đã đo thật Azure bằng dữ liệu giả, 12 request, không lỗi: BASIC trung vị 3371 ms / trung bình 3357 ms; FULL trung vị 3139,5 ms / trung bình 3645 ms. FULL trích đúng 100000 → 200000 ở hai lần thử câu tăng gấp đôi; BASIC không trả amount.

Đây là kết quả lịch sử, không còn test so sánh hai mode trong source. Báo cáo local: .local/full-default-benchmark.json. Mẫu nhỏ, không warm-up, chưa đo ảnh hoặc chi phí DB; không khẳng định ngữ cảnh đầy đủ luôn có latency thấp hơn.
