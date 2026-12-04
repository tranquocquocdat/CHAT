# Mobile Topup — kế hoạch triển khai đến phiếu kiểm tra

> Trạng thái: bản đề xuất chờ người dùng duyệt; chưa sửa code tính năng.
> Phạm vi đã chốt: tạo phiếu nạp để kiểm tra, tương tự luồng chuyển tiền hiện tại.
> For agentic workers: implement sequentially with superpowers:executing-plans after approval.

## Mục tiêu và căn cứ

Thêm nạp tiền điện thoại trả trước trong cùng khung chat. Người dùng nhập SĐT và
mệnh giá qua một hoặc nhiều lượt, sửa/hủy được, xem phiếu đủ thông tin. Không gọi
API tạo giao dịch nạp, không MFA, không trừ tiền hoặc phát hành biên lai thành công.

Nguồn đã đọc:

- [Luồng tổng quan Nạp tiền điện thoại, Confluence v8](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2531295239),
  cập nhật 18/11/2026: cấu hình TOPUP_SETTING, mệnh giá, nhận diện nhà mạng,
  kiểm số dư/hạn mức, review và execution. Chỉ thực hiện phần đến review.
- [Đặc tả Service AI, Confluence v6](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2500624558)
  cũ hơn, chưa liệt kê intent nạp. Cần lấy tên wire theo Azure đã xác minh.
- [Kết quả thử Azure ngày 24/11/2026](../../topup-azure-probe-2026-11-24.json).
  12 request đọc/phân tích, không thực hiện thanh toán hay thay prompt server.

Giữ các thay đổi AI/Ollama đang làm dở trong workspace; không ghi đè để triển khai
topup. Các quyết định dưới đây là đề xuất kỹ thuật, chưa phải code đã hoàn thành.

## Kết quả thử Azure và những điểm phải sửa

| Ca thử | Kết quả thực tế |
| --- | --- |
| Chỉ bật transfer/unknown, gửi “Nạp 50k cho số 0981234567” | HTTP 200 nhưng bị nhận thành transfer.domestic; SĐT nằm trong account_no. Không được dùng cấu hình intent cũ cho tính năng mới. |
| Bật MOBILE_TOPUP viết hoa theo tài liệu nghiệp vụ | HTTP 400 AI_BAD_REQUEST, registry intents.v7 không có mã đó. |
| Bật mobile.topup, transfer.domestic, unknown | HTTP 200, intent mobile.topup, amount=50000, phone_number=0981234567. |
| “Nạp tiền điện thoại” | mobile.topup, chưa có trường dữ liệu. |
| Chỉ SĐT hoặc chỉ “Nạp điện thoại 50k” | Trả đúng trường đã cung cấp, giữ phần còn thiếu. |
| “50k” / SĐT khi task_state.task_type=mobile.topup | relation=continue, change_type=fill. Task state chấp nhận phone_number. |
| Đổi SĐT | relation=continue, change_type=correction. |
| Hủy nạp | relation=continue, change_type=cancel. |
| “Chuyển mẹ 50k” khi bật cả hai nghiệp vụ | Vẫn là transfer.domestic. |
| Nạp 70k | AI vẫn trả amount=70000; Chat phải kiểm mệnh giá, không coi AI là cơ quan kiểm duyệt nghiệp vụ. |

Các ca thành công quan sát được dùng understand.v5. Đây là thử từng ca một lần,
không chứng minh độ chính xác tuyệt đối hoặc hiệu năng P95.

Azure không trả data_requests trong các ca trên, needs rỗng. Chat sẽ tự lấy danh
mục, xác định missing_fields và chọn câu hỏi. Không phụ thuộc LOOKUP_TOPUP_PACKAGES
hoặc thêm lời gọi /answer để dựng nút chọn mệnh giá.

## Hướng thiết kế đề xuất

Chọn một endpoint chat và hai processor nghiệp vụ. Không thêm /chats/topup hoặc
nhét toàn bộ nhánh mới vào TransferProcessor.

```text
React → POST /sami/v1/chats/{chatId}/messages
      → xác thực, idempotency, khóa và transaction tiếp nhận hiện tại
      → lắp task_state → một lần gọi Azure /understand
      → router theo intent và loại phiếu hiện hành
          ├─ transfer.domestic → TransferProcessor
          └─ mobile.topup      → MobileTopupProcessor
      → kiểm chứng dữ liệu, lấy danh mục/số dư/hạn mức
      → lưu phiếu + tin Sami + replay bằng transaction hoàn tất
      → cùng response sáu field cho FE
```

So sánh lựa chọn:

- **Đề xuất:** hai processor, chung orchestration/persistence. Mở rộng được mà
  không đổi cách FE append/prepend hoặc cơ chế retry.
- Thêm topup vào TransferProcessor bằng if/else: ít thay đổi ban đầu nhưng làm
  lớp chuyển tiền tiếp tục dài và dễ lẫn SĐT với STK. Không chọn.
- Tách hẳn phiên/API/DB cho topup: đơn giản từng service nhưng trùng lịch sử,
  chống trùng và khóa. Chưa cần cho demo hai nghiệp vụ.

### Luồng người dùng

1. “Nạp cho số 0981234567” → tạo phiếu topup, kiểm SĐT, xác định nhà mạng từ fixture
   đầu số demo, lấy các mệnh giá cấu hình và hỏi chọn mệnh giá.
2. “50k” hoặc bấm nút 50.000 đ → bổ sung chính phiếu đó, kiểm danh mục, tài khoản
   nguồn, số dư và hạn mức. Đủ điều kiện thì phase=ENOUGH_INFO.
3. “Đổi sang 0912345678” hoặc “Đổi thành 100k” → tăng version, cập nhật ô tương ứng
   và kiểm lại. Không tự chọn mệnh giá gần nhất nếu khách nhập giá trị không hỗ trợ.
4. “Hủy nạp tiền” → đóng phiếu hiện hành, giữ lịch sử và phiên chat.
5. “Nạp 50k cho số 0981234567” → có thể trả phiếu đủ ngay lượt đầu.

Nếu chưa có phiếu, câu trống ngữ cảnh như “50k” cần hỏi làm rõ; không mặc định là
nạp hay chuyển khoản. Không suy SĐT của “mẹ” từ danh bạ người thụ hưởng ngân hàng,
không lấy STK làm SĐT. Chưa có API số điện thoại của chính khách thì hỏi nhập SĐT.

Phiên chỉ có một phiếu hiện hành. Yêu cầu đổi nghiệp vụ rõ ràng tạo phiếu mới và
đóng phiếu cũ trong transaction hoàn tất; lịch sử vẫn giữ snapshot cũ. Lượt mơ hồ
hoặc có hai yêu cầu tiền đồng thời thì hỏi chọn nghiệp vụ trước, giữ nguyên phiếu.
Retry cùng client_msg_id luôn trả lại kết quả đã lưu, kể cả sau khi đổi nghiệp vụ.

### Kiểm chứng dữ liệu

- SĐT luôn là String; chuẩn hóa khoảng trắng/dấu phân cách và +84 theo quy tắc đã
  kiểm thử. Giá trị chuẩn hóa phải khớp bằng chứng trong chính lời nhắn.
- Viết PhoneNumberParser riêng. Trong evidence có cả SĐT và tiền, chỉ loại các
  đoạn SĐT đã nhận diện/kiểm chứng trước khi kiểm amount. Không nới lỏng
  AmountParser của chuyển khoản hoặc biến chuỗi số điện thoại thành tiền.
- Azure có thể trích cả câu làm evidence; đây là ca bắt buộc kiểm thử.
- Nhiều SĐT/mệnh giá khác nhau không tự chọn một giá trị. Hỏi rõ hoặc trả lựa chọn
  có ref gắn draft_id/version; action cũ bị từ chối.
- Nhà mạng lấy từ bảng đầu số fixture trong Chat theo tài liệu. Đây chỉ là dữ
  liệu demo, không khẳng định nhà mạng thực tế của thuê bao; khi nối production
  cần nguồn tra cứu nhà mạng được Backend xác nhận.
- Mệnh giá, phí và hạn mức không lấy từ AI. Phí demo 0 đ phải có cấu hình rõ ràng;
  total_amount = amount + fee, kiểm số dư theo total_amount.
- AI lỗi thì giữ phiếu cũ nhất quán. QR fallback chỉ dành cho chuyển khoản;
  không dùng QR ngân hàng để điền nhầm phiếu nạp.

### API nghiệp vụ mock cần thêm

Mở rộng banking-mock hiện có, không tạo service/process mới.

1. `GET /setting/data-items?groupCode=FEATURE_SETTING&parentGroupCode=GENERAL&dataKey=TOPUP_SETTING`
   theo tài liệu. Trả additionalData.TOPUP_PHONE_PACKAGE và giá trị default.
2. `GET /mock/banking/v1/limits?customer_id=...&service=mobile.topup`: API mock đề
   xuất cho hạn mức nạp, tách khỏi hạn mức chuyển tiền.
3. Tái sử dụng `/mock/banking/v1/accounts` cho nguồn tiền/số dư. Provider-prefix
   fixture và phí demo nằm trong cấu hình topup được quản lý rõ nguồn.

Parser cấu hình chỉ nhận bản ghi ACTIVE, isDeleted=false. Tách dấu |, kiểm số
nguyên dương, deduplicate, sort tăng dần. Chỉ đánh default khi có trong danh sách.
Fixture chuẩn chứa 10k/20k/30k/50k/100k/200k/300k/500k; có fixture lỗi riêng theo
mẫu tài liệu (lặp 10k, default 100k không có trong danh sách). Không tự chèn default
bị thiếu. Khi API/config hỏng, dùng fallback theo tài liệu
[30000,50000,100000,200000,500000], ghi nhận nguồn fallback nội bộ. Lỗi số dư hoặc
hạn mức không được giả thành đủ điều kiện.

### API trả FE

Giữ chat_id, turn_id, phase, image_enabled, user_message, assistant_message.
Nội dung vẫn chỉ nằm trong assistant_message.blocks, active_draft ở tin Sami.

- Thêm block `topup_draft` và component MobileTopupSlip riêng.
- Phiếu có draft_id/version/status, phone_number, provider_code/provider_name,
  amount, source_account {ref,display}, fee, total_amount, missing_fields.
- Tái sử dụng amount_suggestions; chỉ bổ sung default_value nếu danh mục có default
  hợp lệ. Không đưa danh mục lớn hay cấu hình backend lên cấp ngoài response.
- EDIT_DRAFT dùng chung envelope, nhưng changes được kiểm theo loại phiếu:
  topup cho phone_number/amount/source_account_ref; transfer giữ trường hiện tại.
- Không thêm nút thanh toán hoạt động hoặc TB-30 đã bỏ. Phiếu là bản kiểm tra,
  không phải kết quả giao dịch thành công.
- Giai đoạn đầu hỗ trợ text và action. Ảnh vẫn gọi AI theo quy tắc hiện tại;
  topup chỉ dùng bằng chứng text đã kiểm, chưa triển khai OCR nạp tiền từ ảnh.

### Database và tương thích

Đề xuất giữ bốn bảng nghiệp vụ, không thêm topup_draft riêng:

- Liquibase thêm `task_type` vào transfer_draft, default transfer.domestic cho
  bản ghi cũ. Phiếu topup có giá trị mobile.topup. Giữ tên bảng vật lý ở mốc này
  để tránh đổi FK/changelog guard và tăng phạm vi migration không cần thiết.
- Generalize tên model/repository JPA sang TaskDraftEntity/TaskDraftJpaRepository,
  vẫn map bảng transfer_draft. Body JSON theo nghiệp vụ, không nhét SĐT vào STK.
- Session vẫn chỉ current_draft_id; chat_turn vẫn base_draft_id/base_version và
  attempt token. Giữ hai transaction ngắn; không gọi HTTP trong transaction DB.
- Không sửa body_json lịch sử/replay cũ. JSON cũ thiếu loại phiếu được hiểu là
  transfer.domestic khi đọc. API chuyển khoản hiện tại giữ nguyên.
- Schema/check constraints, JPA insert/update, payload projection và vòng cập
  nhật version trong block phải nhận biết topup; không chỉ kiểm transfer_draft.

Phương án đặt topup vào bảng transfer_draft chỉ là lựa chọn giảm phạm vi demo;
đổi tên vật lý sang task_draft có thể làm bằng migration riêng sau khi cần.

## Kế hoạch triển khai theo bước

### 1. Contract AI và kiểm thử chặn nhầm nghiệp vụ

- [x] Lưu các ca Azure đã xác minh làm regression fixtures không có key/token.
- [x] Mở intents_enabled và enum OpenAPI cho mobile.topup.
- [x] Sửa UnderstandModel: validate/retain fields theo intent, giữ phone_number;
      không còn bộ retain năm trường transfer áp dụng cho mọi response.
- [x] Dùng tiếp UnderstandResponse chung, không thêm mapper AI. Nếu đọc secondary
      để chặn hai nghiệp vụ tiền cùng lượt, thêm record tùy chọn tương ứng.
- [x] Test intent hoa bị từ chối, topup không tạo transfer, transfer không hồi quy.

### 2. Mock cấu hình và luật kiểm chứng topup

- [x] Mở rộng banking-mock/server.mjs, bộ test và generator OpenAPI/Postman.
- [x] Mở rộng BankingClient cho settings/limits; dùng chung transport/key banking,
      không dùng credential AI và không thêm lời gọi AI để lấy mệnh giá.
- [x] Thêm TopupSettings parser, PhoneNumberParser, PhoneProviderResolver và bộ
      kiểm chứng evidence theo ngữ cảnh topup.
- [x] Test config trùng/default thiếu/inactive/timeout, SĐT không hợp lệ/+84/nhiều
      SĐT, evidence cả câu, mệnh giá không hỗ trợ, thiếu số dư/vượt hạn mức.

### 3. Persistence chung cho hai loại phiếu

- [x] Thêm changeset Liquibase task_type; không sửa các changeset lịch sử.
- [x] Đổi model/repository ứng dụng sang TaskDraft, giữ bảng vật lý hiện tại.
- [x] Đảm bảo create/update/cancel/switch task đều fenced bằng id/version/attempt.
- [x] Test migration bản sao DB có dữ liệu cũ, startup lặp lại, snapshot/replay
      không thay đổi, JPA Hibernate validate và khóa/cursor/owner isolation.

### 4. Router và processor topup

- [x] Tách lời gọi AI và điều phối lượt ra ConversationOrchestrator/IntentRouter nhỏ;
      TransferProcessor nhận kết quả đã phân tích thay vì gọi AI lần thứ hai.
- [x] Chuẩn hóa kết quả xử lý dùng chung, ví dụ ProcessedTurn, để persistence
      không phụ thuộc tên TransferProcessor.Result.
- [x] Thêm MobileTopupDraft và MobileTopupProcessor: new/fill/correction/cancel,
      đọc nguồn tiền/cấu hình/hạn mức, dựng phiếu và câu hỏi do Chat chọn.
- [x] Kiểm action theo loại phiếu, stale refs, đổi nghiệp vụ và QR/domain isolation.
- [x] Giữ một lời gọi Azure mỗi lượt text/ảnh; action xác định xử lý cục bộ.

### 5. FE và payload

- [x] Sửa BasicChatPayload để không lọc mất trường topup, vẫn giữ projection cũ
      của phiếu chuyển tiền và bỏ metadata nội bộ.
- [x] Thêm topup_draft vào contracts/chat-service.openapi.json và frontend/types.ts;
      cập nhật các generator tương ứng.
- [x] Thêm MobileTopupSlip và lựa chọn mệnh giá vào ChatPanel; giữ append/prepend,
      client_msg_id, active draft/version, retry và bỏ response muộn.
- [x] Test render phiếu nạp, sửa SĐT/amount, action cũ và lịch sử hai loại phiếu.

### 6. Kiểm thử tích hợp và bàn giao

- [x] Java unit/integration + Node banking mock + frontend test/build.
- [x] Postman folder nạp: mở chat → nhập SĐT → chọn amount → sửa → retry → lịch sử
      → hủy; thêm ca đủ ngay lượt đầu, sai SĐT/mệnh giá, thiếu số dư và đổi nghiệp vụ.
- [x] Live smoke trên Azure: phân tích, bổ sung, sửa, hủy và transfer control.
      Đây là kiểm thử thực tế bổ sung, không thay test quyết định chạy độc lập.
- [x] Chạy lại collection chuyển khoản hiện tại để chứng minh không hồi quy.
- [x] Cập nhật README/API/DB/fixture và lệnh demo; chỉ commit code được duyệt,
      không gom các thay đổi AI đang làm dở của người dùng.

## Tiêu chí hoàn tất

“Nạp cho số 0981234567” → “50k” tạo một phiếu nạp cùng draft_id, version tăng,
SĐT giữ số 0 đầu, nhà mạng/mệnh giá/số dư được kiểm theo dữ liệu demo. Sửa/hủy,
retry, lịch sử và chuyển giữa hai nghiệp vụ hoạt động; câu nạp không bao giờ điền
SĐT vào phiếu chuyển khoản. Không có lời gọi thực thi thanh toán/MFA.

## Điểm cần duyệt trước khi code

Đề xuất duyệt giai đoạn text/action đến review, giữ bốn bảng bằng task_type,
dùng cấu hình/mệnh giá/hạn mức mock và nhà mạng theo fixture đầu số. Không cần sửa
prompt/deploy Azure để thử luồng cơ bản đã xác minh; cần triển khai contract và
điều phối ở Chat/FE như trên. Nếu muốn dùng tra cứu nhà mạng thực tế hoặc một
schema DB tách riêng, cần điều chỉnh phần thiết kế tương ứng trước khi thực hiện.
