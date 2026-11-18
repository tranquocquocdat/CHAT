# Đề xuất sửa ChatPay theo SRS và tích hợp Spring AI

Ngày: 16/11/2026. Trạng thái: **người dùng đã chọn phạm vi đề xuất: bám SRS đến phiếu, sửa AI mock và tích hợp Spring AI**.

## Mục tiêu và phạm vi

Người dùng yêu cầu sửa flow theo SRS, làm đúng dữ liệu mock từ AI Service và bổ sung Spring AI. Bản thiết kế này đề xuất sửa phần chuẩn bị phiếu của demo hiện tại; câu hỏi phạm vi xác nhận/kết quả giao dịch mô phỏng đang chờ người dùng trả lời. Chưa coi lựa chọn đề xuất là đã được chấp thuận.

Nguồn hành vi chính: [SRS v4](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2122383948), [SRS FE v3](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2480898317). Chi tiết wire AI/kiểm chứng theo [AI v6](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2500624558), [Mapping v16](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2500788329), [luồng một lượt v6](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2517860397). Đã đọc lại nguồn trong phiên này.

Giữ Java 21, Spring Boot 3.5.x, React, Oracle, Redis và HTTP mock riêng. Dữ liệu nghiệp vụ và khóa xác thực đều giả lập. Lịch sử cùng phiên vẫn là bổ sung người dùng đã yêu cầu; không khôi phục phiên đóng. Xác nhận chuyển tiền, Fund Transfer/MFA thật, FAQ và handoff không tự động mở rộng vào lần sửa này.

## Cách tích hợp Spring AI

API đang dùng là `/internal/ai/v1/understand`, không phải giao thức Chat Completions. Đề xuất duy nhất phù hợp là dùng Spring AI Generic Model API, giữ nguyên API nghiệp vụ của AI Service:

Tham chiếu đã tra cứu: [Generic Model API](https://docs.spring.io/spring-ai/reference/api/generic-model.html), [tương thích Spring Boot](https://github.com/spring-projects/spring-ai/blob/main/README.md), [phát hành 1.1.5](https://spring.io/blog/2026/04/27/spring-ai-1-0-6-1-1-5-2-0-0-M5-available-now/).

- Thêm BOM và `spring-ai-model` dòng 1.1.x tương thích Boot 3.5; chọn bản phát hành có trên Maven Central và xác minh bằng build. Mốc đã xác minh qua thông báo chính thức là 1.1.5; không nâng major Boot trong công việc này.
- Tạo `UnderstandModel` thực thi `Model<UnderstandRequest, UnderstandResponse>`. Request/response/result tuân các interface `ModelRequest`, `ModelResponse`, `ModelResult` với DTO có kiểu và metadata an toàn. `AiClient` trở thành adapter dựng ngữ cảnh tối thiểu và gọi model.
- Transport HTTP giữ header nội bộ, request ID, timeout cấu hình 17 giây, kết nối có giới hạn; không tự retry ngầm làm vượt deadline lượt. Phân loại HTTP 400/401/413/422/429/503/504, timeout và sai response, không gộp mọi lỗi thành unavailable.
- Kiểm enum/kiểu bắt buộc/request ID/version trước khi đọc ứng viên; cho phép metadata/field lạ trong response để tương thích tiến tới. Request vẫn strict, không ép kiểu.
- Không dùng Spring AI chat memory làm nguồn lưu phiên/phiếu; Oracle vẫn sở hữu lịch sử và replay. Không ghi request, ảnh, khóa hay dữ liệu tài khoản vào metric/log.

Các cách đã cân nhắc: chỉ giữ JDK HTTP client không đáp ứng yêu cầu bổ sung Spring AI; đổi mock sang OpenAI API sẽ đổi contract của AI Service và kéo xử lý nghiệp vụ sang prompt. Vì vậy đề xuất Generic Model API thay cho hai cách này. Đây là lựa chọn kỹ thuật đề xuất của agent, chưa phải lựa chọn người dùng đã duyệt.

## Flow phía Chat

1. Mở phiên mới, trả lời chào và cờ `image_enabled`; có cờ dịch vụ tạm dừng để UI khóa nhập theo SRS. Giữ ownership, transaction ngắn, lease và idempotency hiện có.
2. Input text tối đa **500 ký tự** ở FE, BE và OpenAPI. PNG/JPEG tối đa **2 MiB** theo mặc định SRS FE; giới hạn BE có cấu hình, FE lấy cấu hình từ mở phiên. WebP/HEIC chưa có decoder trong repo: công bố rõ giới hạn PNG/JPEG thay vì nhận MIME rồi không xử lý được. Giữ client ID hiện hành và HTTP 201 để tương thích, công bố khác biệt với API cũ.
3. TEXT/IMAGE đi qua model; ACTION xử lý tại Chat. Form bổ sung/sửa dùng `EDIT_DRAFT`, không chuyển form thành câu tự nhiên rồi nhờ AI hiểu lại.
4. Xử lý cổng kỹ thuật/an toàn trước dữ liệu: lỗi AI không sửa dữ liệu phiếu; riêng VietQR đã xác minh được dùng fallback theo quyết định AGENTS/Mapping. Prompt attack từ text dừng lượt; từ image chỉ loại evidence ảnh. Không nhận evidence image khi request không có ảnh, ảnh không OK, hoặc evidence chỉ nằm ở dòng QR/không đọc rõ.
5. `relation=other`/`change_type=none`: giữ nguyên dữ liệu phiếu; `continue/fill`: bổ sung; `correction`: sửa các trường đã kiểm; `new`/`new_recipient`: tạo phiếu mới theo quan hệ đã xác minh; `cancel`: phải có evidence ý hủy trong text hiện tại rồi đóng phiếu, không đóng phiên chat. Không để output AI không liên quan ghi vào phiếu.
6. Kiểm chứng ứng viên, AmountParser, ngân hàng và STK chuỗi. Chỉ hiển thị lựa chọn hợp lệ; nhiều giá trị khác nhau thì chưa chốt trường đó. Danh bạ giữ ở Chat; trùng biệt danh dùng lựa chọn gắn phiên/phiếu/version. Khi đổi bank/STK phải tra lại tên chính thức và vô hiệu lựa chọn cũ.
7. Tra cứu fixture và kiểm K1–K5 theo SRS: ngân hàng hỗ trợ, hạn mức mỗi lần/trong ngày, số dư, rủi ro. Cấu hình chính sách demo mang nhãn giả lập. Thiếu dữ liệu hỏi bank → STK → amount; lookup lỗi cho sửa bank/STK; vượt hạn mức/số dư → `NEED_EDIT`; tài khoản rủi ro → đóng phiếu và `CHAT`; đủ dữ liệu qua mọi gate → `ENOUGH_INFO`.
8. Transaction cuối lưu tin Sami, phiên bản mới nếu dữ liệu thay đổi và replay trước khi trả. Đóng/hủy phiếu cần thao tác persistence rõ ràng để `draft_json` được xóa và version vẫn tăng, tránh phiếu cũ xuất hiện lại. Worker cũ vẫn bị fence bằng ownership/deadline/version.

Response phase đề xuất: `CHAT`, `NEED_INFO`, `NEED_SELECTION`, `NEED_EDIT`, `ENOUGH_INFO`. Phiếu đang mở giữ `PENDING_INPUT`/`PENDING_CONFIRM`; khi đóng phiếu, response có draft null và lịch sử giữ snapshot cũ chỉ đọc. Mọi phase/error mới phải được cập nhật đồng thời trong schema, React và test.

Để React biết phiếu đã đóng dù lịch sử vẫn có thẻ cũ, thêm `active_draft: {draft_id, version}|null` vào response và tin Sami được lưu. Client lấy marker mới nhất làm nguồn xác định phiếu hiện hành, kể cả sau GET/replay; không tự lấy thẻ phiếu cuối lịch sử làm phiếu đang mở. Tin cũ chưa có marker vẫn đọc được bằng fallback hiện hành. Đây là lựa chọn wire bổ sung của demo.

ACTION `SELECT_OPTION` giữ tương thích payload hiện có; thêm `action.type` tùy chọn (mặc định SELECT_OPTION). `EDIT_DRAFT` có `{type, draft_id, version, changes}`; `changes` chỉ nhận `bank_code`, `account_no`, `amount`, `reference`, `source_account_ref`. Chat kiểm kiểu/lookup/ref nguồn/version và tất cả K1–K5, không nhận tên chính thức/display từ client. Thay nguồn chỉ cho ref fixture thuộc chủ phiên.

## Mock AI và hợp đồng

- Schema demo vẫn ghi rõ locally authored, nhưng những field hỗ trợ phải cùng shape nguồn: history turn dùng `text`; `secondary` dùng `{intent,query}`; safety hỗ trợ `location=text|image|null`; metadata cho phép mở rộng. `task_state.fields` cho phép trạng thái ô; với người nhận danh bạ chỉ gửi state, không gửi bank/STK/tên. Không gửi JWT, owner ID, STK nguồn hay danh bạ vào model.
- Mock stateless nhận request strict và trả response kiểm schema. Dùng fixture cho mới/bổ sung/sửa/đổi người nhận/hủy/none/unknown, lựa chọn, safety, image OK/ERROR/TIMEOUT/NOT_A_DOCUMENT, HTTP error và timeout. Các intent ngoài phạm vi không được tự đưa vào `intents_enabled`.
- `500k` ở lượt đầu tạo yêu cầu chuyển tiền; `1tr2` = 1.200.000, `12tr5` = 12.500.000, `2 củ` = 2.000.000. Parser Chat phải đọc toàn evidence tương ứng; không cắt `1tr2` thành `1tr`. Chuỗi STK đứng riêng không tự biến thành số tiền khi đang hỏi STK.
- Khi có task_state, câu bổ sung/sửa tiếp tục đúng phiếu; chỉ đánh dấu new khi có bằng chứng yêu cầu mới. `ok` không coi là xác nhận giao dịch. Thông điệp lạc đề trả unknown/other, không mặc định transfer chỉ vì đang có phiếu.
- Nhánh ảnh thường chỉ mô phỏng OCR cho ảnh fixture được nhận diện bằng hash; ảnh tùy ý không tự tạo dữ liệu tài khoản từ caption. QR vẫn do Chat giải mã, mock không phát lại dữ liệu QR thành OCR.

## Fixture nghiệp vụ và phần chưa thống nhất

Giữ hai người nhận hiện hành và các chủ phiên demo. Bổ sung fixture số dư/hạn mức/rủi ro và nguồn tiền thứ hai để tái hiện SRS. Giá trị là dữ liệu giả lập, được công bố trong README; không trình bày thành hạn mức Sacombank. Số tiền tối thiểu nguồn đang lệch 1.000/2.000 VND: chính sách phải cấu hình, quyết định mặc định demo ghi rõ trong triển khai, không khẳng định nguồn đã thống nhất. SRS FE có giới hạn ảnh 2 MB trong khi SRS chính nhắc 3 MB: đề xuất dùng 2 MiB, công bố lựa chọn này.

## React và API

Render form thiếu/sai trường, chế độ sửa trên phiếu hiện hành, lựa chọn nguồn/người nhận và thông báo theo dữ liệu Chat. Bổ sung `CHAT`/`NEED_EDIT`, cập nhật latest draft khi Chat đóng phiếu để action cũ bị vô hiệu. Input disabled khi dịch vụ tạm dừng/đang xử lý. Giữ retry cùng payload, merge server ID và cursor history. Nút chuyển tiền thật tiếp tục không hoạt động trong phạm vi đề xuất này.

## Kiểm chứng và bàn giao

Baseline trước sửa: mock 8/8 và frontend 12/12 pass. Java 42 test có 4 failure i18n (greeting/header/body locale và catalog), cần chẩn đoán và sửa để suite cuối phản ánh trạng thái thực. Repo không có `.git`; không tạo Git baseline/commit/worktree giả.

Regression phải fail trước sửa: `1tr2`, `500k` lần đầu, lạc đề trên phiếu, none/cancel/new_recipient, source evidence và image gate, HTTP phân loại/schema strict, EDIT_DRAFT stale version và không gọi AI, K1–K5, đóng phiếu không phục hồi dữ liệu cũ. Kiểm privacy trên request HTTP thật và Spring AI model được gọi thực tế qua adapter.

Chạy Maven verify, mock HTTP tests/fixture schema checks, frontend tests/build, rồi smoke React proxy → Chat → HTTP mock. Kiểm lại idempotency/replay/cursor/concurrency và ảnh tạm. Cập nhật OpenAPI generator, fixtures, team-contract, source-audit, response matrix, README và verification. Oracle/Redis nhiều instance và browser QA chỉ công bố pass nếu chạy được hạ tầng tương ứng.

## Quyết định người dùng cần chốt

1. Giữ mốc phiếu như đề xuất, hay thêm xác nhận/kết quả giao dịch mô phỏng? Nếu chọn mở rộng, bổ sung thiết kế event/result/MFA giả lập trước khi viết phần đó.
2. Duyệt thiết kế sửa flow và Spring AI adapter trên, hoặc yêu cầu thay đổi cụ thể.
