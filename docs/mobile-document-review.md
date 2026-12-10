# Rà soát contract theo màn hình — 01/12/2026

## Hiện hành — 09/12/2026

SRS MOBILE phiên bản 52 đồng bộ API result với OpenAPI: Mobile gửi status
SUCCEEDED/FAILED bắt buộc, completedAt tùy chọn. Chat lưu một tin TRANSFER_SYSTEM
hoặc TOPUP_SYSTEM, không gọi AI/Transaction Service. Đã sửa các ví dụ request,
TXN-01/TXN-02, bảng API, retry và hướng dẫn render; giữ hình minh họa.
Xem [bàn giao Mobile](mobile-integration-handoff.md) và [vòng đời phiếu](draft-lifecycle-design.md).
Các ghi nhận dưới đây là lịch sử, không phải contract hiện hành.

## Cập nhật Confluence ngày 02/12/2026

Phiên bản 33 cập nhật ranh giới theo yêu cầu mới: POST messages chỉ TEXT/IMAGE
đi AI; PATCH nhận form/lựa chọn typed; result xác minh kết quả, không AI. Bỏ ACTION
khỏi message sau khi client chuyển route. Planning gồm sáu bước trong
`superpowers/plans/2026-12-02-separate-ai-and-draft-apis.md`; proposal OpenAPI 0.2.0
có hai route mới và giới hạn POST message hiện có. Runtime chưa thay đổi. Đọc lại
vẫn đủ 40 JSON hiện hành + 5 JSON đề xuất và 16 media nodes.

Tiếp theo đã xuất bản phiên bản 32, bổ sung mục 3.7 về hai API dùng chung sửa phiếu
và đồng bộ kết quả đã xác minh. Đặc tả gắn nhãn chưa triển khai, không thay OpenAPI
runtime. Đọc lại kiểm 40 JSON hiện tại + 5 JSON đề xuất bằng hai schema riêng;
giữ đủ 16 media nodes. Thiết kế đầy đủ ở `draft-lifecycle-design.md`, OpenAPI đề
xuất ở `contracts/draft-lifecycle.openapi.yaml`. Chưa thêm code, migration hoặc API
thực thi giao dịch; cần contract upstream tra cứu kết quả trước khi triển khai.

Đã xuất bản [SRS MOBILE](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2552037508/SRS+MOBILE)
phiên bản 31 và đọc lại để kiểm tra:

- Bỏ toàn bộ đoạn mở đầu về đối chiếu source, đường dẫn repo, môi trường cũ và
  quy ước cập nhật mà chủ dự án yêu cầu xóa.
- Chuẩn hóa mục API, request/response, trách nhiệm BE/Mobile, điều kiện render,
  điều hướng, lịch sử/retry và header; giữ các quy tắc UUID/camelCase ở đúng mục.
- Đồng bộ ví dụ lời chào tiếng Việt theo header và câu hỏi thiếu dữ liệu hiện tại.
- Cập nhật TOP-01/TOP-02: xác định SĐT/nhà mạng trước khi hiện mệnh giá; mặc định
  chỉ gợi ý. Làm rõ TRF-02: text do BE tạo, không lặp hướng dẫn khi chỉ thiếu tiền.
- Thu gọn JSON dài trong 11 ô thành mục mở “Xem request / response”.
- Giữ 14 màn và 16 media nodes; 40 JSON mẫu đọc lại hợp lệ theo OpenAPI YAML.
  Không thay code, endpoint hoặc DB trong lần chuẩn hóa tài liệu này.

## Lần đối chiếu trước

Đối chiếu 14 dòng COM-01..08, TRF-01..03, TOP-01..02 và TXN-01 với OpenAPI,
DTO, processor và FE. Giữ hình và thiết kế nghiệp vụ; hai cột API/request-response
mô tả contract hiện hành.

- Sửa request có ID mobile-001 sang UUID; USER.messageId bằng UUID request,
  response không có clientMessageId.
- Thay người nhận không khớp fixture bằng response API thực tế. Bổ sung response
  đầy đủ cho ảnh, chọn người nhận, lượt bổ sung và chọn mệnh giá.
- Màn không gọi Chat ghi rõ không có request/response. TXN-01 không có API thực
  thi/MFA/transactionId; DELETE chỉ đóng phiên, trả 204 body rỗng.
- Bỏ mâu thuẫn cấm lưới mệnh giá, giữ điều kiện render/ẩn option mới nhất.
- Làm rõ GET không điều hướng; replay sau mất response có thể bàn giao lần đầu,
  không mở lặp cùng draftId/version. Lỗi nghiệp vụ có thể là 200/PENDING_INPUT.
- Giữ cursor limit+1, retry, header/ngôn ngữ; không đổi API hoặc code nghiệp vụ.

Nguồn: static/api.yaml, TransferDraftView, TopupDraftView, DraftActions,
TransferProcessor, MobileTopupProcessor và ChatController. Capture 13 cặp
request/response API thật qua Azure trong phiên riêng; mọi phiên được đóng sau
kiểm tra. Log `.local/audit-mobile-screens.log`.

Đã xuất bản Confluence SRS MOBILE phiên bản 27 và đọc lại: 14 màn hình, giữ
16 ảnh; 38 JSON mẫu đều qua kiểm schema OpenAPI hiện hành. Không thêm phụ lục
cuối trang; thay trực tiếp hai cột contract theo từng màn và sửa mô tả mâu thuẫn.
