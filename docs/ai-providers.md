# Kết nối AI Azure

`main` chỉ gọi AI Service Azure qua `POST /internal/ai/v1/understand`.
Đây là API nghiệp vụ, không phải Azure OpenAI trực tiếp.

```yaml
chat:
  ai:
    provider: azure
    timeout-ms: ${AI_TIMEOUT_MS:17000}
    azure:
      base-url: ${AI_BASE_URL:https://ai-service.proudglacier-05bf3bcc.southeastasia.azurecontainerapps.io}
      key: ${AI_INTERNAL_KEY:}
```

Key lấy từ môi trường hoặc `.local/ai-remote.env` bị ignore. Thiếu key thì fail
startup. HTTP gửi X-Internal-Key, X-Request-Id và model typed. Lỗi HTTP/timeout giữ
nguyên phiếu. TEXT/IMAGE gọi một lần, ảnh gốc base64 và QR do AI đọc, không fallback.

Phiên bản hỗ trợ Ollama ở nhánh `feature/ollama-support`. Không còn adapter hoặc
cấu hình local model trong runtime `main`.

Xem [đối chiếu contract Confluence](azure-contract-review.md) về các phần đã khớp
và tính năng đầy đủ chưa triển khai.
