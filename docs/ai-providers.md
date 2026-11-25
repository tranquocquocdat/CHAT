# Chọn AI provider cho Chat Service

Mặc định Chat gọi Azure AI qua HTTP. Có thể chọn Ollama local bằng `chat.ai.provider` trong [application.yml](../chat-service/src/main/resources/application.yml) hoặc biến môi trường `AI_PROVIDER`. Spring Boot ưu tiên biến môi trường hơn giá trị YAML. Không có AI mock lúc chạy và không tự chuyển provider khi lời gọi thất bại.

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

Đổi giá trị mặc định trong YAML thành `provider: ${AI_PROVIDER:ollama}` nếu muốn mặc định riêng; bỏ `AI_PROVIDER` đang có để giá trị đó có hiệu lực. Profile `local` dùng H2 và là mặc định khi không chọn profile; `demo` dùng Oracle. Cấu hình môi trường nằm trong `application-local.yml` / `application-demo.yml`. Lựa chọn DB độc lập với AI provider.

| Provider | HTTP và xác thực | Cấu hình riêng |
| --- | --- | --- |
| `azure` | `POST /internal/ai/v1/understand`, header `X-Internal-Key` và `X-Request-Id` | `AI_BASE_URL`, `AI_INTERNAL_KEY` |
| `ollama` | Native `POST /api/chat`, không gửi key Azure | `OLLAMA_BASE_URL`, `OLLAMA_MODEL` |

Azure ở đây là service nghiệp vụ trả intent/fields/evidence, không phải endpoint Azure OpenAI. Ollama nhận prompt và trả JSON được adapter chuyển sang cùng model nghiệp vụ. Chat tiếp tục kiểm schema và evidence, đối sánh danh bạ, lookup tên, giữ phiếu và lịch sử. JWT, chủ phiên, danh bạ và STK nguồn không gửi sang AI.

Ollama dùng [structured outputs](https://ollama.com/blog/structured-outputs) qua `format` JSON Schema, với temperature bằng 0. Schema của adapter nằm tại `chat-service/src/main/resources/ai/ollama-understand.schema.json`; kiểm chứng nghiệp vụ của Chat vẫn quyết định dữ liệu nào được điền vào phiếu.

## Chạy Azure mặc định trên Windows

Các lệnh dưới chạy từ thư mục gốc repo, cần JDK 21, Maven 3.9+ và Node 22. Cấp `AI_INTERNAL_KEY` bằng biến môi trường hoặc file `.local/ai-remote.env` bị ignore; file này chỉ chứa `AI_BASE_URL` và `AI_INTERNAL_KEY`. Profile local tự import file này theo định dạng properties, bao gồm khi chạy main trực tiếp trong IntelliJ; không cần nhập profile/arguments. Xóa giá trị Active profiles sai nếu đã nhập nguyên `--spring.profiles.active=local` vào ô đó. URL có mặc định trong YAML, chỉ cần cấu hình khi muốn override. Không đưa key vào frontend hoặc Git.

```powershell
# AI_INTERNAL_KEY đã được cấp trong môi trường hoặc .local/ai-remote.env.
Remove-Item Env:AI_PROVIDER -ErrorAction SilentlyContinue
powershell -ExecutionPolicy Bypass -File scripts/stop-local.ps1
powershell -ExecutionPolicy Bypass -File scripts/start-banking-demo.ps1
# Khi Chat đã sẵn sàng:
node scripts/remote-ai-smoke.mjs
```

Mở http://127.0.0.1:5173. `start-banking-demo.ps1` chạy banking mock cổng 8092 rồi gọi `start-local.ps1`; wrapper giữ nguyên cấu hình AI. Nếu chỉ cần fixture nghiệp vụ trong Java, dùng `start-local.ps1` trực tiếp. Script khởi động đọc URL/key Azure còn thiếu từ file riêng, không ép provider hoặc URL. Thiếu key khi chọn Azure khiến bean Java từ chối khởi động; xem `.local/chat.err.log`.

## Chạy Ollama local

Ollama phải đang phục vụ HTTP trên `127.0.0.1:11434`; nếu chưa chạy, mở một terminal riêng và chạy `ollama serve`. Tải model text rồi khởi động Chat trong PowerShell:

```powershell
ollama pull qwen2.5:3b
ollama list
Invoke-RestMethod http://127.0.0.1:11434/api/tags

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

Chat đang chạy giữ môi trường được truyền lúc khởi động. Khối `finally` trả `AI_PROVIDER` của terminal về giá trị trước đó; muốn trở lại Azure phải dừng và khởi động Chat lại. Có thể đặt `OLLAMA_BASE_URL`/`OLLAMA_MODEL` trước khi chạy để đổi máy chủ hoặc model. Ollama không cần key Azure; kể cả file riêng còn chứa key, adapter không gửi key này sang Ollama.

`qwen2.5:3b` chỉ xử lý text. Để OCR ảnh thường, chọn model có vision đã cài trên Ollama bằng `OLLAMA_MODEL`; adapter gửi base64 qua `messages[].images[]`. Mọi lượt IMAGE được chấp nhận đều thử gọi provider trước, kể cả QR đủ dữ liệu. Khi AI lỗi hoặc timeout, Chat vẫn có thể dựng phiếu từ VietQR đã giải mã/kiểm chứng và lookup hợp lệ. Ảnh không có QR hợp lệ phụ thuộc khả năng model, không có fallback OCR cục bộ. Thời gian model khởi động lạnh vẫn chịu `AI_TIMEOUT_MS`; hạn nhận lượt là `TURN_TIMEOUT_MS` (mặc định 25000 ms).

## Chạy Java trực tiếp

```powershell
powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 package
# Azure mặc định: AI_INTERNAL_KEY phải có trong môi trường terminal này.
Remove-Item Env:AI_PROVIDER -ErrorAction SilentlyContinue
java -jar chat-service/target/chat-service-0.1.0.jar --spring.profiles.active=local
```

Lệnh Java trực tiếp không tự nạp `.local/ai-remote.env`; đó là chức năng của script startup. Để chạy Ollama trực tiếp, dùng cùng JAR với `--chat.ai.provider=ollama`. `--spring.profiles.active=demo` chọn Oracle khi hạ tầng và biến môi trường DB đã sẵn sàng. Frontend chạy trong terminal riêng:

```powershell
$env:VITE_CHAT_MODE = 'local'
npm.cmd --prefix frontend run dev -- --host 127.0.0.1
```

## Chạy Compose

Azure mặc định:

```powershell
Remove-Item Env:AI_PROVIDER -ErrorAction SilentlyContinue
docker compose --env-file .local/ai-remote.env up --build -d
docker compose logs -f chat
```

Ollama trên máy host, không cần file key Azure:

```powershell
$previousAiProvider = $env:AI_PROVIDER
try {
    $env:AI_PROVIDER = 'ollama'
    docker compose up --build -d
} finally {
    if ($null -eq $previousAiProvider) { Remove-Item Env:AI_PROVIDER -ErrorAction SilentlyContinue }
    else { $env:AI_PROVIDER = $previousAiProvider }
}
```

[compose.yaml](../compose.yaml) mặc định Ollama URL là `http://host.docker.internal:11434`, có thể override bằng `OLLAMA_BASE_URL`. Ollama phải cho phép kết nối từ container tới host. Compose cho phép key rỗng để chạy Ollama; bean Java vẫn bắt buộc key khi provider là Azure. UI ở http://127.0.0.1:5173, Chat ở http://127.0.0.1:8080. Kết quả kiểm tra thực tế được ghi riêng trong [verification.md](verification.md).
