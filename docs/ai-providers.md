# Chọn AI provider cho Chat Service

Azure là mặc định và là provider dùng để kiểm happy case demo. Ollama vẫn có thể
chọn qua `AI_PROVIDER=ollama` hoặc `chat.ai.provider` trong
[application.yml](../sacompay-chat-service/src/main/resources/application.yml).
Profile `local`/`demo` chọn DB độc lập với provider: local mặc định dùng H2,
demo dùng Oracle. Không có AI mock lúc chạy và không tự đổi provider khi lỗi.

```yaml
chat:
  ai:
    provider: ${AI_PROVIDER:azure}
    timeout-ms: ${AI_TIMEOUT_MS:17000}
    azure:
      base-url: ${AI_BASE_URL:https://ai-service.proudglacier-05bf3bcc.southeastasia.azurecontainerapps.io}
      key: ${AI_INTERNAL_KEY:}
    ollama:
      base-url: ${OLLAMA_BASE_URL:http://127.0.0.1:11434}
      model: ${OLLAMA_MODEL:qwen2.5:3b}
```

| Provider | HTTP | Xác thực |
| --- | --- | --- |
| azure | POST `/internal/ai/v1/understand` | X-Internal-Key và X-Request-Id |
| ollama | Native POST `/api/chat` | Không gửi key Azure |

Azure ở đây là API nghiệp vụ intent/fields/evidence, không phải endpoint Azure
OpenAI. Ollama dùng prompt/schema trong `sacompay-chat-service/src/main/resources/ai/` và
adapter về cùng model nghiệp vụ. Spring ưu tiên biến môi trường hơn YAML.

## Azure mặc định

Cấp key bằng `AI_INTERNAL_KEY` hoặc `.local/ai-remote.env` bị ignore; file riêng
chứa `AI_BASE_URL`/`AI_INTERNAL_KEY`. Profile local tự import file này khi chạy
main/JAR trong IDE; startup script cũng bổ sung URL/key môi trường còn thiếu.
Thiếu key khi chọn Azure khiến Java fail-fast. Không đưa key vào frontend/Git.

Từ repo, dùng JDK 21, Maven và Node:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/start-banking-demo.ps1
```

Mở `http://127.0.0.1:5173`; Java ở 8080, banking mock ở 8092. Wrapper giữ cấu hình
AI hiện có. Nếu không cần banking qua HTTP, dùng `scripts/start-local.ps1` trực
tiếp để lấy fixture nghiệp vụ trong Java. Trong IntelliJ, main class là
`io.marketplace.services.chat.ChatApplication`, working directory là repo; để trống Active
profiles khi dùng local mặc định. Xem [Postman](../postman/README.md).

## Text, ảnh và QR

Mọi lượt TEXT/IMAGE mới đều gọi AI một lần. ACTION sửa form, replay và GET lịch sử
không gọi lại AI. Chat gửi text hoặc ảnh gốc; image request Azure chỉ có
`image_id`, `media_type`, `data_base64`. Không có QR do Chat giải mã trong request.

Azure tự đọc QR/OCR. QR result nằm tại `image.qr_status="qr_decoded"` và
`image.qr_transfer`; candidates có thể rỗng dù QR đủ thông tin. Ảnh chữ dùng
candidate `from=image`, evidence nằm trong description khi image OK. Chat kiểm
kiểu/chuẩn hóa và lookup nghiệp vụ trước khi lập phiếu. Chat không có giải mã QR,
OCR cục bộ hoặc nhánh dựng phiếu dự phòng khi AI lỗi. Lỗi/timeout giữ phiếu cũ
nhất quán và trả thông báo lỗi lượt. Không gửi JWT, owner, danh bạ, tài khoản
nguồn hoặc số dư trong ngữ cảnh AI.

## Ollama tùy chọn

Ollama phải phục vụ HTTP tại URL đã chọn. Model mặc định `qwen2.5:3b` chỉ xử lý
text; ảnh cần model vision có trên máy. Chọn model qua `OLLAMA_MODEL` trước khi
khởi động Chat. Adapter gửi base64 qua `messages[].images[]`. Khả năng đọc QR/OCR
phụ thuộc model; kết quả Azure không chứng minh chất lượng model Ollama.

```powershell
$env:AI_PROVIDER = 'ollama'
$env:OLLAMA_MODEL = 'qwen2.5:3b'
powershell -ExecutionPolicy Bypass -File scripts/start-banking-demo.ps1
```

Để trở lại Azure, bỏ `AI_PROVIDER` hoặc đặt azure rồi khởi động lại Java. Ollama
không cần và không nhận key Azure. Không tự tải/chọn model thay người dùng.
Thời gian khởi động lạnh vẫn chịu `AI_TIMEOUT_MS`; hạn nhận lượt là
`TURN_TIMEOUT_MS` (mặc định 25000 ms).

Compose mặc định dùng Azure và nhận file riêng:

```powershell
docker compose --env-file .local/ai-remote.env up --build -d
```

Nếu chọn Ollama trong Compose, URL mặc định là
`http://host.docker.internal:11434`, có thể override `OLLAMA_BASE_URL`; model
vision cần được cài và phục vụ trên host khi thử ảnh. Xem
[verification](verification.md) để biết lệnh kiểm thực sự đã chạy.
