# Nạp điện thoại

Đã bổ sung luồng nạp điện thoại đến phiếu kiểm tra. Xem [thiết kế và cách chạy](docs/mobile-topup.md).

Luồng BE đã chuyển sang DTO/record, bỏ payload map và field thừa. Xem
[cách đọc source theo luồng](docs/typed-chat-flow.md).

# SAMI ChatPay UTI01

Để demo với bốn API nghiệp vụ mock qua HTTP, dùng
`scripts/start-banking-demo.ps1` thay cho `start-local.ps1`.
Xem [Banking mock: Account, Beneficiary, Bank Directory, Name Inquiry](docs/banking-mock.md)
và [collection Postman riêng](postman/SAMI-Banking-Mock.postman_collection.json).

Demo SacomPay: React → Java 21 / Spring Boot Chat Service → Azure AI (mặc định) hoặc Ollama local → phiếu để khách kiểm tra. Chat giữ phiên, lịch sử, chống trùng, giải mã VietQR và kiểm chứng dữ liệu. Demo dừng ở phiếu, chưa có lệnh chuyển tiền hoặc MFA.

Repo ban đầu chỉ có `AGENTS.md`. Không có source, parent POM, migration, fixture hay OpenAPI để kế thừa; tab IDE `SAMI_CHATPAY_CODEX.md` chưa có trên đĩa. Các contract trong repo này được soạn cho demo, có đối chiếu tài liệu Confluence; xem [đối chiếu nguồn](docs/source-audit.md).

Đã cập nhật theo SRS trong mốc phiếu: form bổ sung/sửa dùng `EDIT_DRAFT`, kiểm fixture số dư/hạn mức/rủi ro, hủy phiếu và theo dõi phiếu hiện hành qua `active_draft`. Contract AI đã được định nghĩa; HTTP AI được gọi qua Spring AI 1.1.5 Generic Model. Xem [thiết kế](docs/superpowers/specs/2026-11-16-srs-flow-spring-ai-design.md) và [ma trận response](docs/chat-response-matrix.md).

Ứng dụng chọn AI bằng `chat.ai.provider` trong [application.yml](chat-service/src/main/resources/application.yml): mặc định `azure`, có thể đổi thành `ollama` hoặc đặt biến môi trường `AI_PROVIDER`. Không có server hoặc chế độ AI mock lúc chạy. Danh bạ, ngân hàng, lookup và dữ liệu nghiệp vụ vẫn dùng fixture SacomPay hoặc banking mock HTTP. Chat kiểm chứng dữ liệu AI, giải mã VietQR và tra tên chính thức. Xem [cấu hình hai provider](docs/ai-providers.md).

## Chạy trên Windows, không cần Docker

Cần JDK **21**, Maven 3.9+, Node **22**. `java -version` và `mvn -version` có thể dùng hai JDK khác nhau; script Maven tự đặt `JAVA_HOME` theo `java.exe` trên PATH.

```powershell
cd E:\IT-project\sami\frontend
npm.cmd ci
cd ..
powershell -ExecutionPolicy Bypass -File scripts/start-local.ps1
```

Mở **http://127.0.0.1:5173**. Chọn hồ sơ demo rồi mở Sami, gửi **“Chuyển mẹ tiền chợ”**, sau đó **“500k”**. Bấm mẫu VietQR hoặc chọn ảnh PNG/JPEG; có thể gửi thêm lời nhắn cùng ảnh. Danh sách người nhận trùng biệt danh có nút chọn, phiếu hiện các ô còn thiếu. Cuộn lên hoặc tải tin cũ để kiểm tra cursor `limit=2`.

Mục **Dữ liệu demo** trên trang chính hiển thị người thụ hưởng và ngân hàng từ cùng fixture Chat Service đang dùng. Tìm không dấu theo tên gợi nhớ/tên người nhận, STK, tên/mã ngân hàng hoặc BIN; dùng **Sao chép STK** / **Sao chép mã** để dán vào chat. Hồ sơ mặc định có 8 người thụ hưởng và 23 ngân hàng (22 hỗ trợ chuyển khoản); tên trùng được đánh dấu. Đổi sang hồ sơ danh bạ trống/trùng biệt danh sẽ tải đúng danh sách tương ứng. API `GET /sami/v1/demo/catalog` cần demo bearer và trả `Cache-Control: no-store`; chỉ có trong profile local/demo, không mở phiên hoặc gọi AI. Danh mục này không hiển thị khi frontend đang chọn Chat Azure để tránh dùng nhầm dữ liệu khác dịch vụ.

Script chạy các tiến trình ẩn, ghi log dưới `.local/` và lưu PID để dừng đúng tiến trình của workspace. Local dùng **H2 chế độ tương thích Oracle và điều phối lượt bằng DB**, không chứng minh Oracle hoạt động. Dữ liệu local bền qua lần restart; UI luôn mở phiên mới và không mở lại phiên đã đóng.

```powershell
node scripts/remote-ai-smoke.mjs
powershell -ExecutionPolicy Bypass -File scripts/stop-local.ps1
```

Với provider mặc định Azure, `AI_INTERNAL_KEY` phải được cấu hình trong biến môi trường hoặc `.local/ai-remote.env` (không commit); Java từ chối khởi động nếu thiếu key. Ollama không yêu cầu hoặc nhận key Azure. Script khởi động Java Chat và React; `start-banking-demo.ps1` thêm banking mock và giữ nguyên lựa chọn AI.

## Chọn Azure hoặc Ollama local

`application.yml` giữ mặc định provider, URL, model và timeout. `start-local.ps1` chỉ đọc `AI_BASE_URL`/`AI_INTERNAL_KEY` từ `.local/ai-remote.env` khi môi trường chưa có; script không ép provider hoặc URL. Profile `local` (H2) và `demo` (Oracle) độc lập với provider AI.

Để dùng Ollama đã chạy trên máy với model text `qwen2.5:3b`:

```powershell
ollama pull qwen2.5:3b
$previousAiProvider = $env:AI_PROVIDER
try {
    $env:AI_PROVIDER = 'ollama'
    powershell -ExecutionPolicy Bypass -File scripts/stop-local.ps1
    powershell -ExecutionPolicy Bypass -File scripts/start-banking-demo.ps1
} finally {
    if ($null -eq $previousAiProvider) { Remove-Item Env:AI_PROVIDER -ErrorAction SilentlyContinue }
    else { $env:AI_PROVIDER = $previousAiProvider }
}
```

Tiến trình Chat vừa chạy giữ provider được truyền lúc khởi động. Muốn trở về Azure, dừng demo và khởi động lại với `AI_PROVIDER=azure` hoặc bỏ override để dùng YAML mặc định. `qwen2.5:3b` chỉ xử lý text; OCR ảnh thường cần model có vision qua `OLLAMA_MODEL`. Với VietQR hợp lệ, Chat vẫn thử gọi AI trước rồi mới fallback từ QR đã kiểm chứng khi AI lỗi. Xem [lệnh Azure, Java trực tiếp và Docker](docs/ai-providers.md).

## Kết nối Chat API Azure thật từ React

Đã bổ sung adapter [remote-api.ts](frontend/src/remote-api.ts) và lưu [OpenAPI từ service](contracts/remote-chat-service.openapi.json). Profile remote dùng API Chat đã triển khai; phần Java/Spring AI local vẫn độc lập.

Trên máy hiện tại đã có cấu hình riêng `frontend/.env.development.local`. Khi thiết lập máy mới, sao chép `frontend/.env.remote.example` sang tên đó rồi điền `REMOTE_CHAT_PASSCODE`, `REMOTE_CHAT_DEVICE_ID`. `REMOTE_IDENTITY_URL` và `REMOTE_CUSTOMER_ID=demo-001` trong ví dụ dùng đúng API login công khai của demo. Proxy giữ JWT trong bộ nhớ và xin JWT mới khi gần hết hạn; `REMOTE_CHAT_TOKEN` chỉ là tùy chọn cho cấu hình dùng token tĩnh. `VITE_CHAT_MODE=remote` chọn adapter; đặt thành `local` để dùng Java local. Restart Vite khi đổi cấu hình. File riêng được loại khỏi Git/Docker; khóa xác thực không dùng tiền tố `VITE_`.

Chạy frontend bằng `npm.cmd run dev -- --host 127.0.0.1` rồi mở http://127.0.0.1:5173. Proxy Vite `/remote-chat` thêm auth phía server; browser không chứa JWT/passcode trong bundle. Profile này dành cho phát triển local; bản production cần gateway có xác thực riêng.

Đã kiểm API thật: mở phiên, `6000d` -> 6.000 VND, retry cùng client ID trả cùng ID tin/version, sửa số tiền bằng action `save` và đọc lịch sử. API thật dùng `client_message_id`, type viết thường, response `message/drafts`, ảnh multipart; adapter chuyển sang model UI hiện hành. Lịch sử service hiện trả danh sách với `after`, nên adapter phân trang cục bộ theo ID tin, không giả định server có `before/limit`. OpenAPI chưa có DELETE: đóng popup chỉ dọn state local và để phiên remote theo TTL server. Không gửi action xác nhận chuyển tiền.

Nút “Chuyển tiền bằng tin nhắn/ảnh” từ greeting gửi đúng `type:"quick_reply"`, `quick_reply_id:"qr:transfer_text"` hoặc `"qr:transfer_image"`, kèm label trong text. Retry giữ client_message_id. Nhánh tin nhắn trả hướng dẫn nhập bank/STK/amount, chưa tự tạo phiếu. Handoff vẫn ngoài mốc; quick reply là khả năng riêng của profile remote, không gửi sang Java local.

Kiểm lại qua chính adapter/proxy:

```powershell
node scripts/remote-chat-smoke.mjs
# Kiểm thêm upload PNG fixture khi có token còn hạn:
$env:REMOTE_CHAT_SMOKE_IMAGE='1'
node scripts/remote-chat-smoke.mjs
```

Flow xác thực đã được xác minh: `GET /demo/v1/access` trên Chat Service trả 204 khi passcode hợp lệ; endpoint này không cấp JWT. Sau đó proxy gọi `POST /mock/identity/v1/token` trên `sacompay-mock` với `{customer_id:"demo-001"}` như web demo, nhận `access_token` và `expires_in=3600`. Không gửi passcode/token cũ sang identity, không tự ký JWT, không tự gửi lại POST nghiệp vụ. Lỗi token tĩnh hết hạn trước đó đã được giải quyết bằng flow này. Smoke cuối đã đạt cả upload VietQR → phiếu 500.000 VND. Xem [chi tiết tích hợp](docs/remote-chat-integration.md).

Đã nối **AI remote** tại `https://ai-service.proudglacier-05bf3bcc.southeastasia.azurecontainerapps.io` qua `POST /internal/ai/v1/understand`, header `X-Internal-Key`. Ngày 17/11/2026 đã kiểm chứng HTTP 200 và luồng React → Java/Spring AI → AI remote: “Chuyển mẹ tiền chợ” → “500k”, cùng phiếu 500.000 VND, replay, lịch sử và VietQR. Key chỉ nằm trong `.local/ai-remote.env` được loại khỏi Git/Docker, không đưa vào React.

```powershell
# Máy mới: tạo .local/ai-remote.env với hai dòng sau, thay key riêng:
# AI_BASE_URL=https://ai-service.proudglacier-05bf3bcc.southeastasia.azurecontainerapps.io
# AI_INTERNAL_KEY=<key riêng>
powershell -ExecutionPolicy Bypass -File scripts/stop-local.ps1
powershell -ExecutionPolicy Bypass -File scripts/start-local.ps1 -SkipBuild
# Sau khi Java khởi động xong:
node scripts/remote-ai-smoke.mjs
```

`start-local.ps1` luôn chọn Chat Java local, kể cả khi file frontend đang chọn Chat Azure; Java chọn Azure hoặc Ollama theo `chat.ai`. Muốn chạy React → Chat Azure thì khởi động Vite riêng theo cấu hình remote Chat ở trên. Local vẫn dùng H2 và điều phối bằng chat_turn; kiểm chứng Azure ngày 17/11 chưa bao gồm Oracle. Khi đó `/openapi.json` của AI trả 404, nên kết quả dựa trên contract demo và response thực tế `understand.v3`, chưa có OpenAPI remote. `/answer` và `/summarize` chưa cần cho mốc phiếu.

## Oracle

```powershell
docker compose --env-file .local/ai-remote.env up --build -d
docker compose logs -f chat
```

UI: http://127.0.0.1:5173 · Chat: http://127.0.0.1:8080. Oracle khởi động lần đầu có thể mất vài phút. Tất cả cổng host trong Compose chỉ bind loopback. `oracle-data` giữ dữ liệu; `docker compose down` dừng dịch vụ và giữ volume.

Profile **demo** dùng Oracle và điều phối lượt bằng DB; Compose nối banking mock HTTP. Profile **local** dùng H2 và là mặc định khi chạy main mà không chọn profile. Cấu hình chung ở `application.yml`; cấu hình DB tách vào `application-local.yml` và `application-demo.yml`. Local tự đọc key trong file riêng `.local/ai-remote.env` khi working directory là gốc repo hoặc module `chat-service`. Cả hai có thể chọn Azure hoặc Ollama và dùng [changelog Liquibase](chat-service/src/main/resources/db/changelog/db.changelog-master.xml) chọn SQL theo dbms; Hibernate chỉ validate. Chưa có adapter/auth production; profile khác local/demo vẫn bị từ chối. Xem [hướng dẫn migration và tiếp nhận DB Flyway cũ](docs/database-liquibase.md); Oracle adoption mặc định tắt, local mặc định bật cho file demo đã có.

| Cấu hình Chat | Mặc định demo |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | Bỏ trống để dùng `local`; đặt `demo` khi chạy Oracle |
| `CHAT_PORT` | `8080` |
| `ORACLE_URL` | `jdbc:oracle:thin:@localhost:1521/FREEPDB1` |
| `ORACLE_USER` / `ORACLE_PASSWORD` | `sami` / `demo-sami-only` |

| `AI_PROVIDER` | `azure`; tùy chọn `ollama` |
| `AI_BASE_URL` | `https://ai-service.proudglacier-05bf3bcc.southeastasia.azurecontainerapps.io` |
| `AI_INTERNAL_KEY` | Bắt buộc khi chọn Azure, cấu hình ngoài Git |
| `OLLAMA_BASE_URL` | `http://127.0.0.1:11434`; Compose dùng `http://host.docker.internal:11434` |
| `OLLAMA_MODEL` | `qwen2.5:3b` (text) |
| `DEMO_FIXTURE_DATASET` | `sacompay`; `legacy` dành cho bộ regression cũ |
| `AI_TIMEOUT_MS` / `TURN_TIMEOUT_MS` | `17000` / `25000` |
| `IMAGE_LIMIT_BYTES` | `2097152` decoded bytes (2 MiB) |
| `SAMI_ENABLED` / `IMAGE_ENABLED` | `true` / `true` |
| `MAX_IMAGE_FAILURES` | `3` lần đọc ảnh thất bại liên tiếp trong phiên; sau đó chỉ nhập chữ |
| `DEMO_MINIMUM_AMOUNT` | `2000` VND; quyết định demo do nguồn 1.000/2.000 chưa thống nhất |
| `DEMO_PER_TRANSFER_LIMIT` / `DEMO_DAILY_LIMIT` | `50000000` / `100000000` VND, chỉ là policy giả lập |
| `IMAGE_TEMP_DIR` | `./tmp-images` |
| `IMAGE_ENCRYPTION_KEY` | khóa AES-256 giả lập 32 byte trong cấu hình demo |

AI_TIMEOUT_MS mặc định 17000 ms. Key Azure phải đặt trong biến môi trường hoặc `.local/ai-remote.env`; không dùng key demo. Chọn Ollama là cấu hình chủ động, không tự đổi provider khi Azure lỗi. Test lỗi/timeout dùng HTTP stub trong Java tests.

## Hồ sơ và dữ liệu giả

| Bearer token | Dữ liệu |
| --- | --- |
| `demo-alice` | 8 người nhận đã lưu từ mock, gồm “Mẹ”, “Cường” và hai “Anh Nam” |
| `demo-bob` | Cùng snapshot demo, chủ phiên khác và hạn mức đã dùng giả để kiểm tra cách ly |
| `demo-empty` | Danh bạ trống |
| `demo-duplicate` | Hai người nhận cùng biệt danh “mẹ” |

Bộ mặc định `sacompay` là snapshot ngày 17/11/2026 từ các API mock người dùng cung cấp: **23 ngân hàng, 8 người thụ hưởng và 63 tài khoản tra tên**. Có 22 ngân hàng hỗ trợ chuyển khoản (Sacombank nội bộ hoặc `NAPAS`); ví EWDEMO không được hỗ trợ. Dữ liệu UTF-8 nằm trong [fixtures/sacompay](chat-service/src/main/resources/fixtures/sacompay). Chat ánh xạ `providerCode` sang `bankNapasCode`, đối sánh biệt danh tại chỗ và lấy tên chính thức theo cặp ngân hàng/STK từ name-inquiry.

Ví dụ: “Mẹ” → VietinBank `(970415, 107870001234)` / `NGUYEN THI MAI`; “Cường” → Vietcombank `(970436, 0123456789)` / `NGUYEN VAN CUONG`; “Anh Nam” trả hai lựa chọn MB/BIDV. STK `0123456789` ở MB trả `TRAN MINH TUAN`, ở ACB trả `LE THI BICH`. CAKE `V0888309634187` giữ nguyên tiền tố chữ. Cặp ngoài fixture không có tên chính thức nên chưa ready. STK là chuỗi; tiền là số nguyên VND, thiếu là `null`. QR fixture thật ở [contracts/fixtures/vietqr](contracts/fixtures/vietqr) vẫn khớp lookup VCB của bộ mới.

`BLOCKED` và `RISK_WARNING` trong snapshot đóng phiếu và trả `CHAT`; `SLOW_INQUIRY` chỉ dùng dữ liệu tĩnh, không mô phỏng độ trễ. `TRANSFER_FAILED` thuộc bước chuyển tiền sau phiếu nên không phát sinh giao dịch. Lượt chat không gọi trực tiếp ba API danh mục; JWT cấp khi refresh chỉ giữ trong bộ nhớ, không lưu trong fixture. Danh bạ và lịch sử chuyển tiền trong snapshot không gửi sang AI.

Làm mới snapshot: `node scripts/refresh-demo-fixtures.mjs`, sau đó build lại Java và restart. Script kiểm tra phân trang đầy đủ trước khi ghi. Bộ `legacy` chỉ phục vụ các kiểm thử Java cũ; test bộ mới kiểm đúng snapshot `sacompay`.

Nguồn chính `source-demo` có số dư giả 20 triệu; nguồn dự phòng `source-reserve` có 200 triệu. `demo-bob` đã dùng giả 75 triệu trong ngày, các chủ khác 0. Thử 30 triệu trên nguồn chính → `NEED_EDIT`/TB-18; đổi nguồn dự phòng bằng form → đủ. Trên `demo-bob`, 30 triệu vượt phần hạn mức ngày còn lại → TB-17. Các giá trị này không đại diện chính sách Sacombank.

## API và curl tối thiểu

### Phản đối và sửa phiếu

Trong cùng phiên, có thể nhắn “Sai số tiền”, “Sai ngân hàng”, “Số tài khoản sai rồi” hoặc “Sai người nhận”. Chat bỏ trường bị phản đối; bỏ tên đã tra khi ngân hàng/STK đổi, rồi hỏi phần còn thiếu. Số tiền và các ô không bị phản đối được giữ lại. “Sai rồi” chưa rõ ô nào sẽ yêu cầu làm rõ và tạm không đánh dấu phiếu đủ thông tin. Có thể trả lời giá trị đúng ở lượt sau, sửa bằng form, hoặc nhắn “Sai số tiền, sửa thành 600k” ngay cùng lượt. Giá trị bị nhắc là sai không được tự điền lại vào phiếu.

Adapter giữ `objection {field,claim,evidence}` từ AI theo đặc tả; chỉ áp dụng field hợp lệ với evidence khớp tin nhắn hiện tại. Chat có fallback cục bộ cho các câu “sai …” rõ ràng trên text; không tuyên bố hiểu mọi cách phản đối tự nhiên. Chưa có câu chính thức TB-05 đầy đủ nên dùng câu hỏi trường thiếu và mã demo làm rõ/nội dung. Đổi sang người nhận mới bằng yêu cầu mới vẫn theo nhánh `new_recipient` hiện có. Kiểm luồng đang chạy bằng `node scripts/objection-smoke.mjs`.

Xem [Chat OpenAPI](contracts/chat-service.openapi.json), [AI OpenAPI](contracts/ai-service.openapi.json), [AI fixtures](contracts/fixtures/understand). Các lệnh dưới đây dùng Bash/Git Bash; thay `CHAT_ID` và `CURSOR` bằng giá trị response. Với PowerShell, dùng `Invoke-RestMethod` hoặc file JSON qua `curl.exe --data-binary @file.json`.

```bash
curl -i -X POST http://localhost:8080/sami/v1/chats \
  -H 'Authorization: Bearer demo-alice'

CHAT_ID='<chat_id vừa nhận>'
curl -s -X POST "http://localhost:8080/sami/v1/chats/$CHAT_ID/messages" \
  -H 'Authorization: Bearer demo-alice' -H 'Content-Type: application/json' \
  -d '{"client_msg_id":"demo-turn-1","type":"TEXT","text":"Chuyển mẹ tiền chợ","language":"vi"}'

curl -s -X POST "http://localhost:8080/sami/v1/chats/$CHAT_ID/messages" \
  -H 'Authorization: Bearer demo-alice' -H 'Content-Type: application/json' \
  -d '{"client_msg_id":"demo-turn-2","type":"TEXT","text":"500k","language":"vi"}'

# Retry sau mất response: gửi lại chính xác cùng ID và payload.
curl -s -X POST "http://localhost:8080/sami/v1/chats/$CHAT_ID/messages" \
  -H 'Authorization: Bearer demo-alice' -H 'Content-Type: application/json' \
  -d '{"client_msg_id":"demo-turn-2","type":"TEXT","text":"500k","language":"vi"}'

curl -s "http://localhost:8080/sami/v1/chats/$CHAT_ID/messages?limit=2" \
  -H 'Authorization: Bearer demo-alice'

CURSOR='<next_cursor vừa nhận>'
curl -sG "http://localhost:8080/sami/v1/chats/$CHAT_ID/messages" \
  -H 'Authorization: Bearer demo-alice' --data-urlencode limit=2 --data-urlencode "before=$CURSOR"

curl -i -X DELETE "http://localhost:8080/sami/v1/chats/$CHAT_ID" \
  -H 'Authorization: Bearer demo-alice'
```

Ảnh gửi JSON `{client_msg_id,type:"IMAGE",text?,image:{media_type,data_base64}}`. Action chọn người nhận gửi `{client_msg_id,type:"ACTION",action:{draft_id,version,option_ref}}`; chỉ nhận ref của đúng phiên/phiếu/phiên bản. POST trả ID lượt, phase, image_enabled và hai tin server; chỉ assistant_message chứa blocks và active_draft; GET trả cùng ID, có `client_msg_id` cho tin khách. `transfer_draft` chứa object `draft`. Text/notice dùng `content`. Lịch sử không chứa ảnh gốc hoặc base64; chỉ có metadata. React giữ preview local trong phiên.

`CHAT` dành cho phản hồi không tiến hành phiếu/phiếu đã đóng; `NEED_INFO` cần bổ sung; `NEED_SELECTION` cần chọn ứng viên người nhận/bank/STK/amount; `NEED_EDIT` cần sửa dữ liệu vi phạm policy; `ENOUGH_INFO` đủ để kiểm tra. Phiếu mở có `PENDING_INPUT`/`PENDING_CONFIRM`. Khác biệt có chủ đích với API cũ: snake_case/blocks, JSON/base64, lịch sử cùng phiên, DELETE 204, mở phiên 201 thay 200, client ID linh hoạt thay UUID v4 và phiếu lồng dưới `draft`. Text đã thống nhất 500 ký tự. PNG/JPEG 2 MiB là giới hạn decoder demo (chưa WebP/HEIC).

Form gửi `{client_msg_id,type:"ACTION",action:{type:"EDIT_DRAFT",draft_id,version,changes:{amount:500000,reference:"tien cho"}}}`; changes chỉ nhận `bank_code`, `account_no`, `amount`, `reference`, `source_account_ref`. Chat kiểm lại toàn bộ, không gọi AI. Text “thôi không chuyển nữa” hủy phiếu và vẫn giữ phiên. Tin Sami (assistant_message trong POST hoặc item trong GET) lưu `active_draft:{draft_id,version}|null`; null làm vô hiệu mọi action trên phiếu cũ kể cả sau tải lịch sử. POST trả thêm `image_enabled`; sau 3 ảnh thất bại liên tiếp chỉ nhập text, ảnh thành công trước ngưỡng sẽ reset đếm.

Spring AI dùng `Model<UnderstandModel.Request,UnderstandModel.Response>` có bean cấu hình, DTO và kiểm kiểu response. Azure gọi `/internal/ai/v1/understand` với X-Internal-Key/X-Request-Id; đây là API nghiệp vụ riêng, không phải Azure OpenAI. Ollama gọi native `/api/chat`, chuyển kết quả về cùng model nghiệp vụ và không gửi key Azure. Chưa có ChatClient, RAG hoặc AI chat memory. Đổi AI_BASE_URL vẫn cần kiểm thử contract. Không tự retry HTTP bên trong lượt; giữ deadline và replay bên Chat. Response cho phép extension, request Azure strict theo OpenAPI. JWT, owner, danh bạ và STK nguồn không gửi sang AI.

Response AI đi trực tiếp bằng record `UnderstandResponse` qua `AiClient.Answer` đến `TransferProcessor`; ứng viên là `Candidate`, dữ liệu phản đối là `Objection`. Không chuyển response trở lại JSON tree để chạy nghiệp vụ. Các record dùng kiểu Java thông thường; `Candidate.value` là `Object` vì contract cho phép chuỗi hoặc số, được kiểm kiểu ở HTTP boundary và kiểm chứng bằng evidence trước khi điền. Số tiền được chuyển sang long chính xác, không làm tròn phần lẻ hoặc giá trị tràn. Bộ lọc phản đối tạo record mới, giữ response gốc.

Xem [danh mục toàn bộ API và model AI](docs/ai-api-models.md): understand đang chạy; answer/summarize đã có record request/response theo tài liệu để chuẩn bị tích hợp, chưa thêm lời gọi HTTP hoặc bật luồng FAQ/handoff.

Hiện HTTP codec và kiểm schema vẫn dùng Jackson. Gson từ2.10 hỗ trợ Java record; nếu tích hợp codec Gson cho API AI, có thể deserialize cùng các record này, đặt `setObjectToNumberStrategy(ToNumberPolicy.BIG_DECIMAL)` cho giá trị số dưới kiểu Object và giữ bước kiểm contract trước khi xử lý. Đây là khả năng tích hợp, chưa phải cấu hình Gson đã bật trong dự án.

## Retry, đồng thời và tính nhất quán

Unique `(chat_id, client_msg_id)` và hash payload bảo vệ chống trùng. Lượt hoàn tất replay response đã commit với nguyên ID server; cùng ID khác payload trả 409 `IDEMPOTENCY_CONFLICT`. Lượt đang xử lý trả 409 `TURN_IN_PROGRESS` (`retryable=true`); UI giữ payload và cho retry. Đổi ID khi retry sẽ tạo lượt mới.

Chat dùng transaction ngắn để nhận lượt và ghi tin khách, commit trước HTTP AI, rồi transaction ngắn để lưu tin Sami, phiên bản phiếu và replay. Row lock, attempt token/deadline và phiên bản phiếu trong DB chặn worker đến muộn. Không dùng distributed/local lease; chat_turn PENDING chặn lượt mới trong cùng phiên. Lượt treo được nhận lại sau deadline **bằng chính client ID và payload cũ**; ID khác vẫn nhận 409 cho đến khi lượt cũ được retry. Chỉ attempt hiện hành được hoàn tất. Đóng phiên khiến completion cũ không được ghi. Phiên bản phiếu tăng đơn điệu trong chat, kể cả khi tạo draft ID mới; lịch sử phiên bản được lưu bất biến.

History dùng sequence tăng dần trong phiên thay vì timestamp; truy vấn keyset `limit+1`, response cũ → mới, cursor gắn với `chatId`, trang cuối `next_cursor=null`, `has_more=false`. React merge theo server ID và client ID, giữ vị trí cuộn khi prepend và bỏ response đến muộn sau đổi/đóng phiên.

Mọi lượt IMAGE được chấp nhận, kể cả QR không kèm text, đều gọi AI phân tích. VietQR do Chat giải mã và kiểm CRC/TLV trước khi điền; tên chính thức từ lookup. Sau khi đã gọi AI, QR đã xác minh đủ dữ liệu vẫn dựng phiếu khi AI lỗi/timeout. QR động khác số tiền trong text yêu cầu khách kiểm tra và không chuyển sang trạng thái đủ thông tin. Ảnh thường/OCR phụ thuộc khả năng provider/model; Ollama `qwen2.5:3b` chỉ hỗ trợ text, cần model vision để đọc ảnh. File tạm được mã hóa AES-GCM và dọn trong `finally`; ảnh được đọc trong bộ nhớ, không qua ImageIO disk cache. File mồ côi sau process chết được dọn ở lần khởi động sau khi quá 24 giờ và instance cũ không còn giữ OS lock.

## Cấu trúc Chat Service

Source Java nằm dưới `chat-service/src/main/java/vn/sacompay/chat`. `ChatApplication` giữ ở package gốc để Spring quét toàn bộ các package con.

| Package | Trách nhiệm |
| --- | --- |
| `api` | REST controller và ánh xạ lỗi HTTP |
| `application` | `ChatService` điều phối một lượt chat |
| `transfer` | Xử lý phiếu, kiểm action/dữ liệu, policy, lựa chọn và nội dung phiếu |
| `persistence` | JPA entity/repository cho phiên, lượt, tin và phiên bản phiếu; `ChatRepository` điều phối lưu trữ/replay |

| `ai` | HTTP AI adapter và Spring AI model |
| `config` | Bean cấu hình AI và locale |
| `demo` | Fixture, danh mục ngân hàng và người thụ hưởng |
| `media` | Giải mã VietQR và kho ảnh tạm mã hóa |
| `message` | Nội dung phản hồi và bản dịch |
| `security` | Xác thực demo |
| `support` | JSON, lỗi ứng dụng và chuẩn hóa định danh tài khoản |

Test được chuyển sang các package tương ứng; test luồng tích hợp nằm trong `transfer`. `ApiErrors`, `ChatLocaleConfiguration` và `DraftActions` có file riêng. Hai hàm kiểm action được chuyển nguyên nội dung từ repository sang `DraftActions`, để phần xử lý phiếu không phụ thuộc persistence.

Đợt chia package ngày 17/11 giữ nguyên logic nghiệp vụ và contract; xem [biên bản kiểm chứng](docs/verification.md#java-package-refactor--2026-11-17). Ngày 18/11, persistence được chuyển sang Spring Data JPA theo chuẩn dự án:

| Entity | Bảng nghiệp vụ hiện có |
| --- | --- |
| `ChatSessionEntity` | `chat_session` |
| `ChatMessageEntity` | `chat_message` |
| `ChatTurnEntity` | `chat_turn` |
| `TaskDraftEntity` | `transfer_draft`, khóa chính `draft_id`; UPDATE cùng dòng khi tăng version |

Mỗi entity có `JpaRepository` riêng. `ChatRepository` giữ API nội bộ hiện tại và hai transaction ngắn bằng `TransactionTemplate`/`JpaTransactionManager`; HTTP AI nằm giữa hai transaction. Khóa phiên dùng `PESSIMISTIC_WRITE`; JPQL update có điều kiện giữ việc kiểm attempt token, deadline và phiên bản phiếu. Lịch sử dùng keyset theo sequence và `PageRequest(limit + 1)`, không dùng offset cho các trang cũ.

ID vẫn do ứng dụng sinh. `AssignedIdEntity` dùng `Persistable` để entity mới được INSERT, tránh `save` hiểu ID có sẵn là dữ liệu cần merge và ghi đè lịch sử. JSON lịch sử/replay/phiếu ánh xạ `@Lob`; entity không được trả trực tiếp ra REST. DTO/record AI giữ nguyên vai trò trao đổi dữ liệu.

Entity dùng Lombok `@Getter`, `@NoArgsConstructor(access = PROTECTED)` và `@Builder` trên constructor khởi tạo. Builder giữ mặc định `ACTIVE`/`PENDING` và lifecycle ID; `nextSeq = 2` sau lời chào seq1. Session chỉ trỏ `current_draft_id`; phiếu hiện tại ở `transfer_draft`, lịch sử phiên bản nằm trong snapshot tin Sami. Record AI tách khỏi entity. Lombok được Spring Boot BOM quản lý, Maven cấu hình annotation processor và loại thư viện này khỏi JAR runtime.

Liquibase quản lý schema; Hibernate chỉ `ddl-auto: validate`, không tự tạo/sửa bảng. `open-in-view: false` giữ persistence context trong phạm vi transaction. SQL legacy được giữ nguyên làm payload Liquibase; Flyway không còn chạy. Kiểm tra local dùng H2 chế độ Oracle; live Oracle vẫn cần kiểm tra trên hạ tầng tương ứng.

## Kiểm tra

Swagger UI: **http://127.0.0.1:8080/swagger-ui/index.html**. OpenAPI: [JSON](http://127.0.0.1:8080/v3/api-docs) / [YAML](http://127.0.0.1:8080/v3/api-docs.yaml). Bấm Authorize và nhập `demo-alice` để Try it out. Xem [hướng dẫn tích hợp đầy đủ](docs/chat-service-integration.md), [migration Liquibase](docs/database-liquibase.md) và [contract nguồn](contracts/chat-service.openapi.json).

Bộ [Postman collection + environment](postman/README.md) có 45 request trong sáu folder: chuyển tiền, retry, sửa phiếu, lịch sử, chọn người nhận, VietQR, nạp điện thoại và hạn mức. Biến local dùng tiền tố `sami` để tránh trùng với environment remote; import hai file JSON trong `postman/` rồi chọn **SAMI Local**.

Format source Java bằng Google Java Format (AOSP, thụt lề 4 khoảng trắng), React/TypeScript/CSS và Node bằng Prettier (2 khoảng trắng). Phiên bản formatter được ghim trong POM và lockfile; `.editorconfig` dùng cùng quy tắc. Các lệnh này giữ nguyên logic và contract:

```powershell
# Thư mục gốc; npm ci ở đây chỉ cài công cụ phát triển.
npm.cmd ci
powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 fmt:format
npm.cmd run format

# Kiểm tra mà không sửa file:
powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 fmt:check
npm.cmd run format:check
```

`scripts/mvn.ps1 clean verify` chạy test, tạo JAR và kiểm format Java. Lần đối chiếu tài liệu ngày 18/11/2026 vẫn là SRS v4 / SRS FE v3 / Mapping v16 / AI v6; xem [đối chiếu tài liệu](docs/source-audit.md). Luồng demo hoàn tất đến phiếu có `review_ready=true` để khách kiểm tra; xác nhận giao dịch, MFA và chuyển tiền nằm ở mốc tiếp theo đã nêu đầu README.

```powershell
powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 test
node --test scripts/runtime-config.test.mjs
cd frontend; npm.cmd test; npm.cmd run build; cd ..
# Hoặc chạy gộp:
powershell -ExecutionPolicy Bypass -File scripts/check.ps1
# Sau khi start-local hoặc Compose dùng dataset sacompay đã sẵn sàng:
node scripts/remote-ai-smoke.mjs
# Ghi chú lịch sử: bộ smoke từng dùng dataset legacy/AI mock;
# hiện không còn đường chạy AI mock.
```

Lệnh và kết quả đã thực sự chạy được ghi trong [docs/verification.md](docs/verification.md). Các kiểm tra H2 không thay cho SIT Oracle nhiều instance. Docker daemon hiện không hoạt động trên máy làm việc ban đầu; Compose và migrations cần được chạy lại trên hạ tầng đó trước khi kết luận tích hợp Oracle đạt yêu cầu.

Kiểm tra hiển thị chat bằng Chrome headless (profile tạm, không dùng phiên Chrome cá nhân), sau khi demo local với dataset `sacompay` đã sẵn sàng:

```powershell
npm.cmd install --prefix .cache/browser-check --no-save --package-lock=false --ignore-scripts --no-audit --no-fund playwright-core
node scripts/browser-chat-smoke.mjs
node scripts/browser-directory-smoke.mjs
```

Mặc định dùng Chrome tại `C:/Program Files/Google/Chrome/Application/chrome.exe`; có thể đặt `CHROME_PATH` và `CHAT_UI_BASE_URL`. Test đi qua UI → Java → AI đang cấu hình nên cần các service sẵn sàng. Ảnh kiểm chứng ghi dưới `.local/chat-*.png`. Test kiểm câu hỏi thực sự nằm trong viewport của khung chat, không chỉ tồn tại trong HTML.

`browser-directory-smoke.mjs` dùng cùng profile Chrome tạm để kiểm tra tải danh bạ/ngân hàng, tìm kiếm, sao chép giữ số 0 đầu, ngân hàng không hỗ trợ và đổi hồ sơ ở desktop/mobile. Test này chỉ đọc API danh mục, không gửi tin chat; ảnh ghi dưới `.local/directory-*.png`.

Sinh lại contract và fixture AI: `node scripts/generate-contracts.mjs`. Sinh QR PNG bằng JDK21 sau khi Maven tải ZXing:

```powershell
java -cp .cache/m2/com/google/zxing/core/3.5.3/core-3.5.3.jar scripts/GenerateVietQr.java contracts/fixtures/vietqr frontend/public/fixtures
```
