# Request Handling Architecture Review

**Ngày**: 08/12/2026  
**Phạm vi**: `api/request` package - Phân tích necessity và cơ hội đơn giản hóa

---

## 1. Kiến trúc hiện tại

### Các thành phần chính

```
Request Flow:
  
  Client Request
       ↓
   Spring DispatcherServlet
       ↓
   ChatRequestBodyAdvice (RequestBodyAdviceAdapter)
       ├─ Đọc request body bytes
       ├─ Parse JSON
       ├─ Validation logic (fields, types)
       ├─ Tạo InboundMessage record (message + payloadHash)
       └─ Set vào InboundMessageContext (RequestScope)
       ↓
   ChatApiDelegateImpl.sendMessage()
       ├─ Gọi inboundContext.get()
       └─ Pass InboundMessage tới ChatService
       ↓
   ChatService.send(inboundMessage)
       └─ Xử lý logic
```

### Các class liên quan

| Class | Vị trí | Mục đích | Complexity |
|-------|--------|---------|-----------|
| `InboundMessage` | `api/request/` | Record: `MessageRequest + payloadHash` | ⭐ Đơn giản |
| `InboundMessageContext` | `api/request/` | RequestScope bean, giữ message trong request | ⭐ Đơn giản |
| `ChatRequestBodyAdvice` | `api/advice/` | Xử lý request body trước bind | ⭐⭐⭐ Phức tạp |
| `MessageValidator` | `service/validation/` | Kiểm tra field (kỹ năng logic) | ⭐⭐ Trung bình |
| `CanonicalPayload` | `utils/` | Hash JSON payload cho idempotency | ⭐⭐ Trung bình |

---

## 2. Phân tích chi tiết

### 2.1 ChatRequestBodyAdvice - Core Logic

**Trách nhiệm:**
1. Intercept request body trước khi Jackson deserialize tự động
2. Parse JSON tree (tối thiểu)
3. Validate strict contract (fields, types)
4. Tạo `InboundMessage` với `payloadHash`
5. Set vào `InboundMessageContext` để controller truy cập

**Tại sao cần custom advice?**

```java
// Nếu dùng Spring auto-deserialize:
// - Không kiểm tra field lạ được phát hiện sớm
// - Không tính payloadHash cho idempotency
// - Không set vào context để toàn request lifecycle dùng

// Custom advice cho phép:
✅ Strict field validation TRƯỚC bind
✅ Reuse original JSON bytes để tính hash  
✅ Tạo wrapper enriched (message + hash)
✅ Fail-fast cho schema violations
```

**Hạn chế hiện tại:**
- Validation logic mix với deserialization → khó test
- Error handling embedded (tất cả throw LocalizedApiException)
- Hỗ trợ 3 request types (MESSAGE, EDIT_DRAFT, UPDATE_RESULT) → khó mở rộng

### 2.2 InboundMessage & InboundMessageContext

**Mục đích:**
```java
// Separates:
// - What we received: message (DTO generated từ OpenAPI)
// - Metadata: payloadHash (cho idempotency)
// - Lifecycle scope: RequestScope bean (1 value per HTTP request)
```

**Lợi ích:**
- ✅ Controller đơn giản: `chatService.send(inboundContext.get())`
- ✅ Tránh pass parameter qua nhiều layer
- ✅ Idempotency context có sẵn toàn request

**Chi phí:**
- RequestScope bean = thêm 1 lookup per request
- Magic: `inboundContext.get()` phức tạp hơn tham số tường minh

---

## 3. Có cần thiết không?

### ✅ **CÓ cần**

**Core purpose không thể bỏ:**

1. **Strict validation TRƯỚC bind**: 
   - Spring auto-deserialize cho phép extra fields
   - Advice cho phép reject lạ sớm
   - Bắt buộc: idempotency, bảo mật schema

2. **Idempotency (payloadHash)**:
   - Cần original JSON bytes (trước deserialize)
   - Tính hash canonical để retry detect
   - Không thể làm được trong normal deserializer

3. **Multi-type routing**:
   - Cùng endpoint nhận MESSAGE, EDIT_DRAFT, UPDATE_RESULT
   - Mỗi type có validation khác nhau
   - Advice cho phép custom logic per-type

### ✗ **Có thể bỏ được**

Nếu chúng ta:
- Cho phép extra fields (REST normal behavior)
- Bỏ idempotency detection
- Tách riêng endpoints cho mỗi request type
- Dùng Spring auto-validation (@Valid, @Validated)

---

## 4. Đơn giản hóa được không?

### Sự thực tế

**Tình hình hiện tại:**
- `ChatRequestBodyAdvice` = 160 dòng code chế độ
- Validation logic `~50 dòng` cho fields + types
- Tính hash idempotency `~5 dòng`

**Có thể refactor thành:**

#### **Option A: Giữ nguyên (Recommended)**
✅ **Ưu điểm:**
- Lợi ích idempotency rõ ràng
- Strict contract enforcement
- Clear responsibility phân tách

❌ **Nhược điểm:**
- 160 dòng middleware code

#### **Option B: Tách validation thành validator**

```java
// Trước:
ChatRequestBodyAdvice (160 dòng) = parse + validate + hash + context

// Sau:
ChatRequestBodyAdvice (60 dòng)
  ├─ Đọc bytes → JSON
  ├─ Parse message via mapper
  └─ Set context

MessageRequestValidator (50 dòng)
  └─ Validate fields + types (reusable)

PayloadHasher (10 dòng)
  └─ Tính hash
```

**Chi phí:**
- Tách 2 file mới → +2 file, -50 dòng logic
- MessageValidator + PayloadHasher có thể unit test riêng
- Advice vẫn gọi `validator.validate() + hasher.hash()`

**Lợi ích:**
- ✅ Separation of concerns rõ hơn
- ✅ Dễ test riêng validation logic
- ✅ Advice compact hơn (60 dòng)
- ✅ Validator tái dùng cho unit test

---

## 5. Phân tích RequestScope Bean

### InboundMessageContext là cần thiết?

```java
// Hiện tại:
class ChatApiDelegateImpl {
  private final InboundMessageContext inboundContext;
  
  public ResponseEntity<SendResponse> sendMessage(String chatId, MessageRequest body) {
    // body tham số là DTO đã bind, nhưng:
    return ResponseEntity.ok(chatService.send(chatId, inboundContext.get()));
    // Lấy từ context (message + payloadHash)
  }
}

// Tại sao không dùng body trực tiếp?
// 1. body chỉ có MessageRequest, không có payloadHash
// 2. payloadHash cần original JSON bytes trước deserialize
// 3. Nên context lưu (message + hash) pair
```

**Xây dựng lại?**
```java
// Option 1: Pass payloadHash qua header
// - POST body: MessageRequest (normal DTO)
// - Header: X-Payload-Hash: <hash>
// - Nhận: delegate(body, payloadHash)
// Nhược điểm: Yêu cầu client gửi thêm header

// Option 2: ResponseEntity trả record wrapper
// - Advice: Tạo wrapper (message + hash)
// - Return wrapper từ converter
// Nhược điểm: Break Spring convention

// Option 3: Keep RequestScope (hiện tại)
// ✅ Recommendation: Hiệu quả, convention compliant
```

---

## 6. Recommendation

### Phương án: **Refactor Advice + Tách Validator**

**Mục tiêu:**
- Giữ lại idempotency + strict validation
- Tách logic thành các unit có thể test độc lập
- Giảm 50-60 dòng advice code

**Thực hiện:**

#### Step 1: Tách RequestValidator
```java
// NEW: service/validation/RequestValidator.java
public class RequestValidator {
  public void validateMessageFields(JsonNode root) {
    // fields(), exactFields() logic
  }
  
  public void validateEditDraftFields(JsonNode root) {
    // lifecycle logic cho EDIT_DRAFT
  }
  
  public void validateUpdateResultFields(JsonNode root) {
    // lifecycle logic cho UPDATE_RESULT
  }
}
```

**Chi phí:** +1 file, ~50 dòng, 100% tái dùng  
**Lợi ích:** Rõ ràng, test độc lập

#### Step 2: Tách PayloadHasher
```java
// Có sẵn CanonicalPayload.hash() - giữ nguyên
// Advice chỉ gọi: payloadHash = CanonicalPayload.hash(root, json.mapper)
```

**Chi phí:** Không thêm (đã có)  
**Lợi ích:** Rõ ràng mục đích

#### Step 3: Rút gọn Advice
```java
@ControllerAdvice
@RequiredArgsConstructor
public class ChatRequestBodyAdvice extends RequestBodyAdviceAdapter {
  private final Json json;
  private final InboundMessageContext inboundContext;
  private final RequestValidator validator;  // NEW
  private final MessageValidator messageValidator;
  
  @Override
  public HttpInputMessage beforeBodyRead(...) {
    byte[] bytes = input.getBody().readAllBytes();
    JsonNode body = json.mapper.readTree(bytes);
    
    if (parameter.getParameterType() == MessageRequest.class) {
      validator.validateMessageFields(body);  // NEW
      var message = parseMessage(body);  // Extract helper
      message.setLanguage(ContextUtils.language());
      messageValidator.validateFields(message);
      inboundContext.set(new InboundMessage(
        message, 
        CanonicalPayload.hash(body, json.mapper)  // Clear intent
      ));
    } else {
      validator.validateLifecycleFields(body);  // NEW
    }
    
    return new HttpInputMessage() { /* same */ };
  }
  
  private MessageRequest parseMessage(JsonNode root) {
    // Extract message parsing logic
  }
}
```

**Chi phí:**
- Advice: 160 → 90 dòng
- RequestValidator: +50 dòng  
- Net: -10 dòng, nhưng +rõ ràng

#### Step 4: Tái cấu trúc helpers
```java
// Move static helpers thành utils riêng:
// - JsonNodeUtils.string(), fields(), exactFields()
// - ImageInputParser.parse()
// → Reusable across components
```

---

## 7. So sánh chi phí / lợi ích

| Sự lựa chọn | Chi phí | Lợi ích | Recommendation |
|-------------|--------|---------|---|
| **Keep as-is** | Low | ❌ Advice 160 dòng, khó test | ❌ Có cải thiện |
| **Refactor: Tách validator** | Medium (+1 file, ~30 dòng net) | ✅ Clear logic, testable, reusable | ✅ **GÓP ĐỦ** |
| **Fully decompose** | High (+5 files) | ✅ Modular nhưng có thể over-engineer | ❌ Không cần |
| **Drop & use Spring @Valid** | High (mất idempotency) | ❌ Không, bỏ strict contract | ❌ **KHÔNG KHUYẾN** |

---

## 8. Kế hoạch hành động

### Phase 1: Thiết kế (không coding)
- [ ] Duyệt RequestValidator spec
- [ ] Duyệt tách logic helpers
- [ ] Duyệt lại test coverage

### Phase 2: Implement (1-2 tiếng)
- [ ] Tạo `service/validation/RequestValidator.java`
- [ ] Tạo `utils/JsonNodeUtils.java` (helpers)
- [ ] Tạo `utils/ImageInputParser.java`
- [ ] Refactor `ChatRequestBodyAdvice.java` (gọi validator)
- [ ] Update unit tests

### Phase 3: Verify
- [ ] Compile + build
- [ ] Run existing tests
- [ ] Curl POST /messages (test contract enforcement)

---

## 9. Kết luận

### Trả lời user

**Câu hỏi:** `common.request` có cần thiết không?

**Trả lời:**
- ✅ **CÓ cần thiết** (idempotency + strict validation)
- ✅ **CÓ thể đơn giản hóa** bằng tách validator
- 📊 **Hiệu ứng:** -10 dòng code, +rõ ràng logic

### Hiện trạng
- `InboundMessage` record: **✅ Cần thiết** (message + hash pair)
- `InboundMessageContext` RequestScope: **✅ Cần thiết** (lifecycle management)
- `ChatRequestBodyAdvice`: **✅ Cần thiết** nhưng **có thể refactor** (tách validator)

### Recommendation
**Làm việc này khi nào?**
- Hiện tại: Keep để tập trung vào features
- Sau 1-2 feature: Refactor theo Phase 2 (đơn giản, không break)
- Mục tiêu: Code quality, không block business

---

## Tài liệu tham chiếu

- Spring RequestBodyAdviceAdapter: https://spring.io/
- Idempotency pattern: Mapping & SRS $5.1
- Validator pattern: `MessageValidator.java` (reference)
