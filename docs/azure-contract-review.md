# Đối chiếu contract AI Azure — 04/12/2026

> Cập nhật ưu tiên 08/12/2026: đã bỏ Bean Validation response, bộ coercion riêng và tree-filter theo intent. AI client bind trực tiếp typed DTO; giữ HTTP/JSON/body rỗng/request_id. Các mô tả kiểm schema runtime bên dưới là lịch sử. Xem [ranh giới kiểm tra hiện tại](trusted-upstream-cleanup.md).

## Tín hiệu ảnh hưởng quyết định của Chat

Đọc lại trang API AI 2524020838 qua MCP ngày 04/12: vẫn phiên bản 9. Contract
không có một trường action chung. Ba enum AiRelation/AiChangeType/AiImageStatus
chỉ biểu diễn một phần tín hiệu, không có nghĩa Chat đã xử lý đầy đủ contract.

| Tín hiệu | Quyết định theo tài liệu | Code hiện tại |
| --- | --- | --- |
| intent | Chọn nghiệp vụ/luồng trả lời/chuyển nhân viên | Bật chuyển tiền, nạp và unknown; chưa bật Q&A/handoff |
| relation + change_type | Mới, tiếp tục, sửa, đổi người nhận, hủy, không thay đổi | Có enum. Đổi người nhận chưa có nhánh độc lập: tạo mới dựa vào relation=new và không phải correction. Đổi intent với relation=other là ngoại lệ đã chốt theo Azure thực tế |
| safety.prompt_attack + location | text: dừng lượt; image: loại dữ liệu ảnh, tiếp tục phần text | Hiện prompt_attack=true dừng toàn bộ lượt, chưa phân biệt location |
| image.status | TIMEOUT/ERROR: không cập nhật; NOT_A_DOCUMENT: vẫn dùng text | Hiện mọi status khác OK đều dừng khi input có ảnh |
| qr_status + qr_transfer | Chỉ dữ liệu QR hợp lệ; nhận diện ngân hàng qua bank_resolutions | Chỉ dùng QR khi OK/qr_decoded; không decoder/fallback cục bộ |
| bank_resolutions | Một nhóm resolved hợp lệ mới xác định được ngân hàng | Có mapping NAPAS → directory SacomPay; nhiều nhóm không gộp; no_match rỗng vẫn cho đối sánh Bene |
| fields và số giá trị khác nhau | Quyết định điền hay để trống/hỏi lại; không tự chọn một trong nhiều giá trị | Có projection theo intent và distinct candidate; chưa so recipient_name_on_image với tên chính thức |
| objection | Phản đối ô nào thì hỏi lại ô đó khi chưa có giá trị mới | Chưa map/xử lý; đang dùng flow hỏi ô thiếu/sửa qua API typed đã chốt |
| option_choice/source_account/amount_ref | Xác minh tham chiếu trước khi áp dụng lựa chọn | Chưa xử lý từ AI; dùng API typed hoặc yêu cầu khách nhập rõ |
| secondary/faq_query/needs | Xử lý ý phụ, chọn dữ liệu và gọi answer | Chưa triển khai trong phạm vi hai nghiệp vụ |
| request_id/schema_version/language | Tương quan/schema/ngôn ngữ; không phải lệnh giao dịch | Có kiểm schema/correlation; Mobile header quyết định ngôn ngữ |
| reason/meta/debug | Chẩn đoán, không dùng làm lệnh điều hướng nghiệp vụ | Không dùng để quyết định phiếu |

Đây là kết quả review, chưa thay đổi các hành vi hoặc khôi phục tính năng đã bỏ.
Tài liệu có điểm chưa thống nhất: mục 4.2 giới hạn change_type cho transfer, nhưng
A.1 và ví dụ topup có tạo/sửa/hủy và change_type=fill. Không suy từ câu giới hạn
đó rằng topup không có change_type. AI không trả quyết định đủ điều kiện thực thi
giao dịch; Chat vẫn phải tra dữ liệu nghiệp vụ, xác định ô thiếu và hạn mức.

Nguồn đọc qua MCP:

- [Danh sách API – AI Service](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2524020838): căn cứ luồng ảnh gốc/QR và nạp điện thoại hiện hành.
- [Đặc tả thiết kế SERVICE AI](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2500624558): còn mô tả Chat tự giải mã QR, khác trang API mới.

Kết luận: khớp hợp đồng HTTP và phần dữ liệu phục vụ happy case hiện tại;
chưa hỗ trợ toàn bộ tính năng trong contract chung của AI.

| Nội dung | Code hiện tại |
|---|---|
| POST `/internal/ai/v1/understand` | Khớp, mỗi TEXT/IMAGE một lời gọi |
| Content-Type, X-Internal-Key, X-Request-Id | Khớp; request ID header bằng body; không gửi token/customerId |
| Timeout Chat 17 giây | Khớp mặc định, cấu hình qua AI_TIMEOUT_MS |
| schema_version, request_id, turn_id, language, intents_enabled, message | Khớp; ngôn ngữ lấy từ header Mobile |
| Ảnh gốc image_id/media_type/data_base64; text rỗng khi chỉ có ảnh | Khớp; không tự giải QR/fallback |
| intent/relation/change_type, fields, safety, meta, image.qr_transfer | Đã có model typed và map sang hai nghiệp vụ |
| task_state fields.state/missing/last_question | Gửi ngữ cảnh tối giản; chưa gửi đủ value/options/image_descriptions |
| history | Gửi history rỗng; lịch sử vẫn lưu tại Chat, chưa gửi cửa sổ hội thoại sang AI |
| bank_resolutions | Đã map typed. Chỉ dùng một kết quả resolved có bankCode NAPAS 6 số; đổi chính xác qua bankNapasCode của directory sang mã ngân hàng SacomPay rồi Name Inquiry. Không fallback alias hoặc QR BIN; directory_version/evidence giữ làm metadata |
| source_account, amount_ref, option_choice, objection, customer_context | Chưa xử lý theo AI; chọn tài khoản/sửa phiếu đi API typed tại Chat |
| message.images nhiều ảnh | Chưa hỗ trợ; Mobile hiện gửi một ảnh/lượt |
| traceparent | Chưa truyền W3C trace context; đang có request_id và turn_id |
| /answer, /summarize, FAQ/handoff/account inquiry | Ngoài phạm vi hai nghiệp vụ hiện tại |
| Kiểm chứng evidence tại Chat | Đã bỏ theo yêu cầu chủ dự án tin tưởng upstream ngày 02/12; khác hướng dẫn trong tài liệu AI |

Trường hợp chỉ nêu biệt danh người nhận (ví dụ “mẹ”), một mục no_match không có mã ngân hàng, STK hoặc evidence không phải lựa chọn ngân hàng của khách. Chat vẫn đối sánh danh bạ Bene; một người nhận thì điền ngân hàng/STK từ Bene và tra tên chính thức. Mục rỗng này cũng không xóa ngân hàng đã xác định khi khách chỉ bổ sung số tiền. Có bank/account/QR rõ ràng, evidence hoặc nhiều nhóm phân giải thì không dùng biệt danh để ghi đè.

Rà soát field bắt buộc/null theo API AI phiên bản 9: xem [ma trận validation](ai-field-validation.md). Model đã tách request/response và component; kiểm Bean Validation khi gửi/nhận. Đây là kiểm cấu trúc, không khôi phục kiểm bằng chứng nghiệp vụ.

Không tự khôi phục bước kiểm evidence, đếm ảnh lỗi hoặc kho ảnh chỉ vì tài liệu cũ
còn mô tả: đây là các lựa chọn tinh gọn đã chốt. Với ảnh NOT_A_DOCUMENT có text,
code hiện hỏi gửi lại ảnh; chưa dùng riêng phần text như nhánh đầy đủ của tài liệu.

`main` chỉ dùng Azure. Phiên bản hỗ trợ local model được giữ tại nhánh
`feature/ollama-support`, commit `56023c9`. Không đổi base URL/key sang SIT tự động;
chọn môi trường bằng AI_BASE_URL và AI_INTERNAL_KEY trong file riêng/biến môi trường.
