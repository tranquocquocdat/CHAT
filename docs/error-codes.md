# ChatPay error codes

Source: `contracts/chat-error-codes.json`; Java constants: `ErrorCode.java`.

`errors[].code` is numeric; constant names are for source code only. HTTP status and showMessage retain their meanings. Messages may include contextual details and follow the request language.

This table lists the 19 errors used by the current Chat Service flow. Legacy invoice, OTP and wallet errors are excluded. Numbers 400.01 to 400.06 remain reserved; new ChatPay 400 codes start at 07. The shared unexpected-500 code remains 002.S00.500.00. ADMIN_LOCK remains an exception usage example in source and is excluded from the Mobile integration table.

| HTTP | Code | Constant | Message (EN) | Message (VIE) | New / Existing |
|---|---|---|---|---|---|
| 400 | `013.S01.400.07` | `INVALID_REQUEST` | Invalid request. | Yêu cầu không hợp lệ. | New |
| 400 | `013.S01.400.08` | `INVALID_CURSOR` | Invalid history cursor. | Con trỏ lịch sử không hợp lệ. | New |
| 401 | `013.S01.401.01` | `AUTHENTICATION_REQUIRED` | Valid access token is required. | Cần token truy cập hợp lệ. | New |
| 404 | `013.S01.404.01` | `CHAT_NOT_FOUND` | Chat session was not found. | Không tìm thấy phiên hội thoại. | New |
| 409 | `013.S01.409.01` | `IDEMPOTENCY_CONFLICT` | Request ID was already used with different content. | Mã yêu cầu đã được dùng với nội dung khác. | New |
| 409 | `013.S01.409.02` | `TURN_IN_PROGRESS` | The request is still being processed. | Yêu cầu đang được xử lý. | New |
| 409 | `013.S01.409.03` | `STALE_DRAFT` | The draft version or state has changed. | Phiên bản hoặc trạng thái phiếu đã thay đổi. | New |
| 409 | `013.S01.409.04` | `TURN_FAILED` | The previous request cannot be resumed. | Không thể tiếp tục yêu cầu trước đó. | New |
| 409 | `013.S01.409.05` | `TURN_OBSOLETE` | The request no longer matches the current draft. | Yêu cầu không còn phù hợp với phiếu hiện tại. | New |
| 409 | `013.S01.409.06` | `TRANSACTION_NOT_FINAL` | The transaction has no final result yet. | Giao dịch chưa có kết quả cuối cùng. | New |
| 409 | `013.S01.409.07` | `TRANSACTION_MISMATCH` | The verified result does not match the approved draft. | Kết quả đã xác minh không khớp phiếu được duyệt. | New |
| 409 | `013.S01.409.08` | `TRANSACTION_ALREADY_LINKED` | The transaction is already linked to another draft. | Giao dịch đã được liên kết với phiếu khác. | New |
| 413 | `013.S01.413.01` | `IMAGE_TOO_LARGE` | The image exceeds the permitted size. | Ảnh vượt quá dung lượng cho phép. | New |
| 415 | `013.S01.415.01` | `IMAGE_DISABLED` | Image messages are disabled. | Chức năng gửi ảnh đang tắt. | New |
| 415 | `013.S01.415.02` | `UNSUPPORTED_IMAGE` | The image format is not supported. | Định dạng ảnh không được hỗ trợ. | New |
| 503 | `013.S01.503.01` | `SAMI_UNAVAILABLE` | Chat service is temporarily unavailable. | Dịch vụ hội thoại tạm thời không sẵn sàng. | New |
| 503 | `013.S01.503.02` | `PERSISTENCE_UNAVAILABLE` | Chat data storage is temporarily unavailable. | Hệ thống lưu dữ liệu hội thoại tạm thời không sẵn sàng. | New |
| 503 | `013.S01.503.03` | `RESULT_LOOKUP_UNAVAILABLE` | Transaction result lookup is unavailable. | Chưa thể tra cứu kết quả giao dịch. | New |
| 500 | `002.S00.500.00` | `INTERNAL_SERVER_ERROR` | Internal Server Error. | Lỗi hệ thống. | Existing |

Framework errors without a dedicated constant use `013.S01.<HTTP>.00`, for example `013.S01.405.00`. Unexpected HTTP 500 errors use the shared code above. Do not reuse bill, OTP or source-account codes for unrelated chat errors.

Missing draft fields are successful chat responses, not HTTP errors. AI failures handled by the chat flow return a SAMI message and preserve the draft; internal AI adapter markers are not Mobile error codes.
