# Luồng chat dùng DTO và record

Giữ hai nghiệp vụ chuyển tiền/nạp điện thoại tới phiếu kiểm tra, text/ảnh,
bổ sung/sửa, lựa chọn ứng viên, hủy, retry và lịch sử. Azure vẫn mặc định;
Ollama local vẫn cấu hình riêng. Không có lệnh thực thi giao dịch.

## Đọc code theo luồng

1. `api/dto/InboundMessageDeserializer`: kiểm JSON đầu vào đúng kiểu và tính
   hash trên nguyên request gốc. Kết quả là `InboundMessage(MessageRequest, hash)`.
2. `ChatService`: kiểm dữ liệu, replay, khóa phiên và gọi processor; không giữ
   transaction DB trong lúc gọi AI/banking.
3. `ChatTurnProcessor`: gọi AI một lần rồi chọn transfer/topup; ACTION xử lý cục bộ.
4. `ai/dto/UnderstandRequest` và `UnderstandResponse`: cấu trúc con có kiểu rõ ràng;
   chuỗi dùng `Candidate<String>`, tiền dùng `Candidate<Long>`.
5. `TransferDraft`/`MobileTopupDraft`: dữ liệu nghiệp vụ thật với Lombok builder;
   `DraftProgress` chỉ giữ trạng thái cần để hỏi tiếp và kiểm điều kiện.
6. `ProcessedTurn`: phiếu, phase, các `ChatBlock` có kiểu và cờ kết thúc lượt.
7. `ChatRepository`: lưu tin/lượt/phiếu và final version trong transaction ngắn;
   trả `SendResponse`. Lịch sử trả `HistoryPage` với cùng `ChatMessage` đã lưu.

Các response FE là record trong `api/dto`. `ChatBlock` tách text, notice, phiếu,
lựa chọn và gợi ý tiền; public draft view không chứa workflow nội bộ.
Không cần thư viện mapper hoặc các bước Map → DTO → Map.

## Những phần đã bỏ

- Wrapper `TransferDraft` bọc map, `metadata()` và các thao tác get/put theo tên field.
- `BasicChatPayload` lọc whitelist đệ quy sau khi dựng response.
- `Json.map`, `Json.str`, reader không có kiểu và các helper không có người gọi.
- State chỉ ghi nhưng không dùng: `sources`, `review_ready`, `is_new_recipient`,
  `source_options`, `action_button`, `_settings_fallback`.
- `_was_corrected` không còn lưu vào phiếu; thông báo sửa chỉ tồn tại trong lượt đó.
- DTO của `/answer`, `/summarize` chưa có đường chạy.
- Ba validator phụ; một `MessageValidator` xử lý các loại input đã được bind đúng kiểu.
- Các field FE không có producer; tài khoản nguồn lấy từ API danh mục thay vì
  nhét lại vào mỗi phiếu. Các hint riêng của Chat remote tách khỏi DTO local.

`field_states`, danh sách ứng viên chưa chọn, options đang hỏi và version không
phải field thừa: chúng giữ cho bổ sung nhiều lượt và lựa chọn đúng phiếu hoạt động.

## DB và dữ liệu cũ

Không đổi entity, bốn bảng, cột hoặc changelog Liquibase. `StoredChatJson` là nơi
duy nhất đọc/tương thích snapshot và replay cũ; không viết lại lịch sử khi đọc.
Khóa chủ phiên, cursor, attempt/base/version và chống trùng giữ nguyên.

JSON tree chỉ dùng ở boundary: đọc request gốc để giữ hash, kiểm response AI trước
bind để không ép kiểu sai, và đọc CLOB cũ. Các map còn lại là bảng tra có kiểu cụ
thể (mã ngân hàng, tài khoản fixture, thông báo, khóa phiên), không phải payload
nghiệp vụ. Migration lịch sử V3 giữ nguyên code xử lý schema cũ.

Xem [kết quả kiểm chứng](verification.md) và [model AI](ai-api-models.md).

## Điều phối lượt bằng DB

Không còn SessionLease hoặc Redis. Transaction nhận lượt khóa dòng chat_session,
kiểm tra chat_turn, ghi PENDING rồi commit trước lời gọi AI. Transaction hoàn tất
kiểm attempt token, deadline, draft ID/version trước khi lưu phiếu/tin/replay.
Retry COMPLETE trả kết quả đã lưu; PENDING còn hạn trả409; cùng client ID/payload
được tiếp quản sau deadline nếu base vẫn khớp. ID mới không vượt qua lượt PENDING.
Không giữ transaction hoặc row lock trong suốt thời gian chờ AI.

## Constants và cấu hình

- `ai/AiContract`: intent, relation, change type, trạng thái ảnh, phiên bản schema,
  provider và đường dẫn API AI. `AiJsonField` giữ tên property của envelope AI.
- `support/DraftField`: tên field dùng chung khi kiểm chứng, bổ sung và sửa phiếu.
- `support/ChatProtocol`: loại block, ngôn ngữ, trạng thái field, mức thông báo,
  đường dẫn Chat và giới hạn đầu vào. Các trạng thái phiên/lượt/phiếu tiếp tục
  dùng enum sẵn có.
- `support/NoticeCode` và `ErrorCode`: mã thông báo và mã lỗi; không so sánh mã
  bằng chuỗi tự nhập trong processor.
- `support/IntegrationContract`: header nội bộ, route banking và mã setting.
  Header/media type chuẩn HTTP dùng constants của Spring.
- `demo/DemoDefaults`: mệnh giá gợi ý và giá trị mặc định của catalog demo.
- `frontend/src/constants.ts`: giá trị giao thức và giới hạn chung của React;
  kiểu dữ liệu và test vẫn có giá trị wire độc lập để phát hiện thay đổi contract.

Prompt Ollama nằm tại `resources/ai/ollama-understand-prompt.txt`; nội dung không
đổi so với prompt trước refactor. URL, credential, provider, model và timeout vận
hành vẫn cấu hình trong `application.yml`. Các default trong constructor phục vụ
khởi tạo trực tiếp được đặt tên rõ ràng. Fixture, migration lịch sử, thông báo
hiển thị và metadata schema không phải là mã điều khiển luồng để gom chung vào
một lớp constants.
