# Internationalization (i18n) Implementation

## Overview

This document describes the complete internationalization support added to the SAMI ChatPay Chat Service. All hardcoded Vietnamese strings have been moved to language-specific properties files, and the system now supports both Vietnamese (vi) and English (en) based on the `Accept-Language` header.

## Implementation Date

December 2, 2026

## Supported Languages

- **Vietnamese (vi)** - Default language
- **English (en)**

## How It Works

### 1. Language Detection

The system detects the user's preferred language through the `X-LanguageCode` header in HTTP requests:

```
X-LanguageCode: vi    # Vietnamese
X-LanguageCode: en    # English
```

If no language is specified, the system defaults to Vietnamese.

### 2. Message Files

All user-facing messages are stored in two properties files:

- `src/main/resources/messages.properties` - Vietnamese messages (default)
- `src/main/resources/messages_en.properties` - English translations

### 3. MessageService

The `MessageService` class handles message retrieval:

```java
@Component
public class MessageService {
    public String getMessage(String key) {
        // Returns message in user's language from UserContext
    }
    
    public String getMessage(String key, Object... args) {
        // Returns formatted message with parameters
    }
    
    public String getBilingual(String key, Object... args) {
        // Returns both Vietnamese and English versions
    }
}
```

### 4. UserContext

The `UserContext` ThreadLocal stores the user's language preference for the current request:

```java
public class UserContext {
    private final String customerId;
    private final Locale locale;
    private final String timezone;
    
    public static UserContext getCurrent() { ... }
    public static void setCurrent(UserContext context) { ... }
    public static void clear() { ... }
}
```

## Message Categories

### Error Messages

- Field validation errors
- Authentication errors
- Image processing errors
- Banking service errors

Example:
```properties
# Vietnamese
error.invalid_message_type=Loại tin nhắn không hợp lệ.

# English
error.invalid_message_type=Invalid message type.
```

### Service Messages

- Service status messages
- System notifications
- Processing feedback

Example:
```properties
# Vietnamese
service.unavailable=Sami đang tạm ngưng phục vụ.

# English
service.unavailable=Sami is temporarily unavailable.
```

### Transfer Messages

- Transfer draft questions
- Validation messages
- Policy messages

Example:
```properties
# Vietnamese
transfer.ask_bank=Bạn muốn chuyển đến ngân hàng nào?
transfer.amount_question=Quý khách cung cấp số tiền cần chuyển cho {0} tại {1} nhé.

# English
transfer.ask_bank=Which bank do you want to transfer to?
transfer.amount_question=Please provide the amount you want to transfer to {0} at {1}.
```

### Topup Messages

- Mobile topup questions
- Validation messages
- Policy messages

Example:
```properties
# Vietnamese
topup.ask_phone=Bạn muốn nạp cho số điện thoại nào?
topup.missing_amount=Sami đã nhận thông tin số điện thoại.\n\nQuý khách vui lòng cung cấp mệnh giá (VND) mong muốn nạp nhé.

# English
topup.ask_phone=Which phone number do you want to top up?
topup.missing_amount=Sami has received the phone number.\n\nPlease provide the topup amount (VND) you would like.
```

### AI Processing Messages

- AI analysis status
- Prompt validation messages

Example:
```properties
# Vietnamese
ai.analysis_failed=Chưa phân tích được yêu cầu. Bạn hãy thử lại bằng tin nhắn mới.

# English
ai.analysis_failed=Could not analyze the request. Please try again with a new message.
```

### Request Filter Messages

- Header validation errors

Example:
```properties
# Vietnamese
filter.language_invalid=X-LanguageCode phải là vi hoặc en.
filter.header_missing=Thiếu header {0}.

# English
filter.language_invalid=X-LanguageCode must be vi or en.
filter.header_missing=Missing header {0}.
```

## Updated Components

### 1. RequestContextFilter

- Injected `MessageService` using **`@RequiredArgsConstructor`** with `final` fields
- Sets `UserContext` early in request processing
- Uses i18n for all validation error messages
- Properly cleans up `UserContext` after request completion

**Key changes:**
```java
@Component
@RequiredArgsConstructor
public class RequestContextFilter extends OncePerRequestFilter {
    private final Json json;
    @Value("${chat.headers.require-metadata:false}")
    private final boolean requireMetadata;
    private final MessageService messages;
    
    @Override
    protected void doFilterInternal(...) {
        // Set locale early
        UserContext.setCurrent(new UserContext(null, new Locale(language), null));
        
        try {
            // Process request
            chain.doFilter(request, response);
        } finally {
            UserContext.clear(); // Always clean up
        }
    }
}
```

### 2. ChatService

- Uses `MessageService` for error messages
- Replaced hardcoded "Chưa xử lý được yêu cầu..." with `ai.request_failed` key

### 3. ChatTurnProcessor

- Uses `MessageService` for all processing messages
- Replaced hardcoded AI analysis messages with i18n keys

### 4. TransferProcessor

- Injected `MessageService` and `DraftActions` via **`@RequiredArgsConstructor`** constructor
- All question and policy messages use i18n
- Changed `question()` and `content()` methods from static to instance methods

**Key changes:**
```java
@Component
@RequiredArgsConstructor
public class TransferProcessor {
    private final BankingData banking;
    private final MessageService messages;
    private final DraftActions draftActions;
    
    private String question(List<String> missing, TransferDraft draft) {
        if (TransferForm.missingAllTransferDetails(missing))
            return messages.getMessage("transfer.missing_all");
        if (missing.contains(DraftField.BANK)) 
            return messages.getMessage("transfer.ask_bank");
        // ... etc
    }
}
```

### 5. MobileTopupProcessor

- Injected `MessageService` and `DraftActions` via **`@RequiredArgsConstructor`** constructor
- All question and policy messages use i18n
- Changed `question()` method from static to instance method

**Key changes:**
```java
@Component
@RequiredArgsConstructor
public class MobileTopupProcessor {
    private final BankingData banking;
    private final MessageService messages;
    private final DraftActions draftActions;
    
    private String question(List<String> missing) {
        if (missing.size() == 2 && ...)
            return messages.getMessage("topup.missing_phone_and_amount");
        // ... etc
    }
}
```

### 6. ApiErrors

- Injected `MessageService` using **`@RequiredArgsConstructor`**
- All exception handler messages use i18n

**Key changes:**
```java
@RestControllerAdvice
@RequiredArgsConstructor
public class ApiErrors {
    private final MessageService messages;
    
    @ExceptionHandler(...)
    ResponseEntity<ErrorResponse> invalid(Exception e) {
        return error(ApiException.bad(messages.getMessage("api.invalid_json_or_params")));
    }
}
```

### 7. ApiException

- Added new static factory methods that accept `MessageService` parameter
- Methods: `missing(MessageService)`, `pending(MessageService)`, `stale(MessageService)`

**Key changes:**
```java
public class ApiException extends RuntimeException {
    public static ApiException missing(MessageService messages) {
        return new ApiException(
                ErrorCode.NOT_FOUND,
                ErrorCode.CHAT_NOT_FOUND,
                messages.getMessage("exception.chat_not_found"),
                false);
    }
    
    public static ApiException pending(MessageService messages) { ... }
    public static ApiException stale(MessageService messages) { ... }
}
```

### 8. DraftActions

- Converted from static utility class to Spring **`@Component`**
- Injected `MessageService` using **`@RequiredArgsConstructor`**
- All validation methods are now instance methods

**Key changes:**
```java
@Component
@RequiredArgsConstructor
public final class DraftActions {
    private final MessageService messages;
    
    public void validateChanges(DraftChanges changes) {
        if (...) throw ApiException.bad(messages.getMessage("draft.invalid_changes"));
        if (...) throw ApiException.bad(messages.getMessage("draft.invalid_amount"));
        // ... etc
    }
}
```

### 9. ChatRepository

- Already had `MessageService` injected
- Updated all `ApiException.missing()`, `pending()`, `stale()` calls to pass `messageService`
- Updated all `DraftActions.validateChanges()` to use instance: `new DraftActions(messageService).validateChanges()`

**Key changes:**
```java
// Lambda references
.orElseThrow(() -> ApiException.missing(messageService))

// Direct calls
throw ApiException.pending(messageService);
throw ApiException.stale(messageService);

// DraftActions
new DraftActions(messageService).validateChanges(changes, taskType);
```

### 10. DraftEditService

- Injected `MessageService` using **`@RequiredArgsConstructor`**
- Uses DraftActions as instance component

**Key changes:**
```java
@Service
@RequiredArgsConstructor
public class DraftEditService {
    private final ChatRepository repository;
    private final TransferProcessor transfers;
    private final MobileTopupProcessor topups;
    private final Json json;
    private final MessageService messages;
    
    public SendResponse edit(...) {
        new DraftActions(messages).validateChanges(request.getChanges());
        // ...
    }
}
```

## Message Key Naming Convention

Message keys follow a hierarchical naming pattern:

```
<category>.<subcategory>.<specific>

Examples:
- error.invalid_message_type
- service.unavailable
- transfer.ask_bank
- topup.missing_amount
- ai.analysis_failed
- filter.header_missing
```

## Testing

To test different languages:

### Vietnamese (default)
```bash
curl -H "X-User-ID: user123" \
     -H "X-LanguageCode: vi" \
     -H "Content-Type: application/json" \
     -X POST http://localhost:8081/sami/v1/chats/CHAT-001/messages \
     -d '{"clientMessageId":"msg-001","type":"TEXT","text":"chuyển tiền"}'
```

### English
```bash
curl -H "X-User-ID: user123" \
     -H "X-LanguageCode: en" \
     -H "Content-Type: application/json" \
     -X POST http://localhost:8081/sami/v1/chats/CHAT-001/messages \
     -d '{"clientMessageId":"msg-001","type":"TEXT","text":"transfer money"}'
```

## Total Message Keys Added

- **Error Messages**: 18 keys
- **Service Messages**: 2 keys
- **Greeting Messages**: 1 key
- **Idempotency Messages**: 2 keys
- **History Messages**: 6 keys
- **Validation Messages**: 1 key
- **Transfer Messages**: 11 keys
- **Topup Messages**: 8 keys
- **AI Processing Messages**: 3 keys
- **Request Filter Messages**: 3 keys
- **General Chat Messages**: 1 key
- **API Error Messages**: 2 keys
- **Draft Edit Messages**: 5 keys
- **Exception Messages**: 3 keys

**Total: 66 message keys** in both Vietnamese and English

## Benefits

1. **User Experience**: Users can interact with the system in their preferred language
2. **Maintainability**: All user-facing text is centralized in properties files
3. **Extensibility**: Easy to add new languages by creating new properties files
4. **Consistency**: All messages follow the same retrieval pattern
5. **Type Safety**: Message keys are referenced as strings with IDE support
6. **Testing**: Easy to verify message correctness in different languages

## Future Enhancements

1. Add more languages (e.g., zh-CN, ja, ko)
2. Implement message key validation at build time
3. Add translation management tools
4. Support regional variations (e.g., vi-VN, en-US, en-GB)
5. Add currency and number formatting based on locale

## Migration Notes

- All hardcoded Vietnamese strings have been removed from Java code
- Static methods that used hardcoded strings have been converted to instance methods
- Static utility classes converted to Spring Components where appropriate (e.g., `DraftActions`)
- **Used `@RequiredArgsConstructor` with `final` fields for all dependency injection** (clean, concise code)
- `@Value` annotations work seamlessly with Lombok's `@RequiredArgsConstructor`
- UserContext lifecycle is properly managed in RequestContextFilter (set at start, clear at end)
- All exception factory methods now accept MessageService parameter for i18n support

## Lombok Best Practices Applied

1. **`@RequiredArgsConstructor`**: Automatically generates constructors for all `final` fields
2. **`final` fields**: Ensures immutability and works with Lombok
3. **`@Value` with Lombok**: Constructor parameters are automatically generated, including `@Value` annotated fields
4. **Cleaner code**: Removed verbose `@Autowired` constructors in favor of Lombok annotations

## Build Status

✅ **Build Successful** - December 2, 2026
- Maven compile: SUCCESS
- All i18n messages integrated
- No hardcoded strings remaining in production code
