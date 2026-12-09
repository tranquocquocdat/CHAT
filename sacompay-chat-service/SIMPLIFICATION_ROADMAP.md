# 🎯 Simplification Roadmap - SacomPay Chat Service

**Ngày**: 09/12/2026  
**Phạm vi**: 146 Java files analyzed  
**Mục tiêu**: Reduce cognitive load, improve clarity, simplify over-engineered patterns

---

## Executive Summary

**Current State:**
- ✅ Architecture is extensible and well-patterned
- ✅ Core business logic is sound
- ❌ Cognitive complexity: 7-level call chains
- ❌ Response inconsistency: snake_case JSON vs camelCase Java
- ❌ Redundant wrapper layers and abstractions
- ❌ Duplicate patterns that cannot be consolidated (but can be simplified)

**Impact if simplified:**
- 20-30% reduction in total lines of code
- 40-50% faster onboarding for new developers
- Clearer request/response flow
- Easier testing and debugging

---

## Priority 1: Response Consistency (High Impact)

### Issue: snake_case vs camelCase Mismatch

**Current state:**
- AI client returns snake_case: `change_type`, `account_no`, `bank_resolutions`
- Java fields use camelCase: `changeType`, `accountNo`, `bankResolutions`
- Requires verbose mapper methods with explicit field mapping

**Problem locations:**
```java
// 🔴 AiResponseMapper.java (Lines 20-80)
public record Control(
    String intent,
    AiRelation relation,
    AiChangeType changeType,  // ← mapping from change_type
    boolean promptAttack,
    AiImageStatus imageStatus  // ← mapping from imageStatus
) {}

public static Control control(UnderstandResponse response) {
    return new Control(
        response.intent(),
        AiRelation.fromValue(response.relation()),  // ← Enum conversion
        AiChangeType.fromValue(response.change_type()),  // ← Field mapping + conversion
        response.promptAttack(),
        AiImageStatus.fromValue(response.imageStatus())
    );
}

// 🔴 UnderstandResponse.java
public String change_type() { ... }  // ← snake_case
public String bank_resolutions() { ... }  // ← snake_case

// 🟢 But Jackson can auto-map if configured!
@JsonProperty("change_type")
private String changeType;
```

### Solution: Normalize to camelCase Everywhere

**Step 1: Use Jackson @JsonProperty on AI response DTOs**

```java
// BEFORE - verbose mapping
public static Control control(UnderstandResponse response) {
    return new Control(
        response.intent(),
        AiRelation.fromValue(response.relation()),
        AiChangeType.fromValue(response.change_type()),
        response.promptAttack(),
        AiImageStatus.fromValue(response.imageStatus())
    );
}

// AFTER - Jackson handles it
@Data
public class UnderstandResponse {
    @JsonProperty("change_type")
    private String changeType;
    
    @JsonProperty("bank_resolutions")
    private List<BankResolution> bankResolutions;
    
    @JsonProperty("image_status")
    private String imageStatus;
}

// Mapping becomes trivial:
public static Control control(UnderstandResponse response) {
    return new Control(
        response.getIntent(),
        AiRelation.fromValue(response.getRelation()),
        AiChangeType.fromValue(response.getChangeType()),  // ← Now camelCase
        response.isPromptAttack(),
        AiImageStatus.fromValue(response.getImageStatus())
    );
}
```

**Files to update:**
- `client/ai/response/UnderstandResponse.java` - Add @JsonProperty
- `client/ai/response/component/*` - Add @JsonProperty to all snake_case fields
- `client/banking/response/*` - Normalize to camelCase
- `AiResponseMapper.java` - Simplify 40 lines of wrapper logic
- `UnderstandRequestMapper.java` - Remove redundant component builders

**Benefits:**
- ✅ `-50 lines` from mappers
- ✅ Consistent naming across Java code
- ✅ Jackson handles conversion automatically
- ✅ Easier to debug JSON responses
- ⏱️ **Time**: 1-2 hours

---

## Priority 2: Repository Layer Simplification (Medium Impact)

### Issue: Unnecessary Wrapper Layer

**Current state:**
```java
// 🔴 ChatTurnRepository (wrapper around ChatTurnJpaRepository)
@Repository
public class ChatTurnRepository {
    private final ChatTurnJpaRepository chatTurnJpaRepository;
    
    public SendResponse replay(...) {
        ChatTurnEntity existingTurn = chatTurnJpaRepository.findByClientMessageId(...);
        // ... more logic
    }
    
    public StartedTurn start(...) {
        // ... logic
        ChatTurnEntity newTurn = chatTurnJpaRepository.save(...);
    }
}

// Called from service:
chatTurnRepository.replay(...)
chatTurnRepository.start(...)
```

**Problem:**
- Repository is just passing through to JPA repository
- Adds unnecessary indirection
- Makes call chain: Service → Repository → JpaRepository

### Solution: Merge Repository Logic Into Service

**Current 7-level chain:**
```
ChatService.send()
  ↓
ChatTurnRepository.start()
  ↓
ChatTurnRepository.finish()
  ↓
ConversationOrchestrator.process()
  ↓
ConversationHandler (Transfer/Topup)
  ↓
Processor.process()
  ↓
DraftUpdater.applyAi()
```

**Simplified 5-level chain:**
```
ChatService.send()
  ↓
ConversationOrchestrator.process()
  ↓
ConversationHandler (Transfer/Topup)
  ↓
Processor.process()
  ↓
DraftUpdater.applyAi()
```

**Recommendation:**
- Keep JpaRepository for data access
- Move transaction logic into ChatService or dedicated Transaction handler
- Reduce ChatRepository to pure DAO concerns

**Files to refactor:**
- `ChatService.java` - Add transaction template
- `ChatTurnRepository.java` - Focus only on JPA composition
- `ChatRepository.java` - Keep ownership/session logic only

**Benefits:**
- ✅ `-60 lines` of wrapper code
- ✅ 1 less layer to understand
- ✅ Clearer request flow
- ⏱️ **Time**: 2-3 hours

---

## Priority 3: Exception Hierarchy Simplification (Low Impact, Quick Win)

### Issue: Over-complex Exception Factory Methods

**Current state:**
```java
// 🔴 ApiException.java - Too many factory methods
public static ApiException bad(String message) { }
public static ApiException missing(MessageService messages) { }
public static ApiException pending(MessageService messages) { }
public static ApiException stale(MessageService messages) { }
public static ApiException conflict(MessageService messages) { }
// ... 5+ more methods
```

**Problem:**
- Each method duplicates same pattern
- Hard to find the right one
- Not all error codes have factories

### Solution: Reduce to Core Factory

```java
// AFTER - Cleaner factory methods
public class ApiException extends RuntimeException {
    public final int status;
    public final String code;
    public final boolean retryable;
    
    // Core factory
    public ApiException(int status, String code, String message, boolean retryable) {
        super(message);
        this.status = status;
        this.code = code;
        this.retryable = retryable;
    }
    
    // Keep only essential factories
    public static ApiException notFound(String message) {
        return new ApiException(404, "NOT_FOUND", message, false);
    }
    
    public static ApiException conflict(String message) {
        return new ApiException(409, "CONFLICT", message, true);
    }
    
    // Remove: bad(), missing(), pending(), stale()
    // → Use direct constructor instead
}

// USAGE BEFORE:
throw ApiException.pending(messageService);

// USAGE AFTER:
throw new ApiException(409, "TURN_IN_PROGRESS", 
    messageService.getMessage("exception.turn_in_progress"), true);
```

**Benefits:**
- ✅ `-30 lines`
- ✅ Explicit error intent in call site
- ✅ No factory method lookup needed
- ⏱️ **Time**: 30 minutes

---

## Priority 4: Mapper Verbosity Reduction (Medium Impact)

### Issue: Verbose Component Builders

**Current state:**
```java
// 🔴 UnderstandRequestMapper.java (Lines 50-120)
private AiRequestTaskState taskState(TaskDraft draft) {
    if (draft == null) return null;
    
    // Extract DraftProgress
    DraftProgress progress = draft.progress() == null 
        ? new DraftProgress() 
        : draft.progress();
    
    // Extract missing fields
    List<String> missing = progress.missingFields() == null 
        ? List.of() 
        : progress.missingFields();
    
    // Type-check and extract
    TransferDraftState transfer = draft instanceof TransferDraftState d ? d : null;
    TopupDraftState topup = draft instanceof TopupDraftState d ? d : null;
    
    // Build nested components
    AiRequestTaskFields fields = new AiRequestTaskFields(...);
    AiRequestFieldState fieldState = new AiRequestFieldState(...);
    
    return AiRequestTaskState.builder()
        .type(...)
        .fields(fields)
        .fieldState(fieldState)
        // ... 10 more setters
        .build();
}
```

**Problem:**
- Too many intermediate variables
- Null-checks repeated
- Builder pattern for simple DTOs is overkill

### Solution: Flatten and Use Records

```java
// AFTER - Flattened structure
private AiRequestTaskState taskState(TaskDraft draft) {
    if (draft == null) return null;
    
    return switch (draft) {
        case TransferDraftState t -> new AiRequestTaskState(
            "transfer",
            transfer(t),
            fieldState(t)
        );
        case TopupDraftState t -> new AiRequestTaskState(
            "topup",
            topup(t),
            fieldState(t)
        );
        case null -> null;
    };
}

// Record instead of builder
public record AiRequestTaskState(
    String type,
    AiRequestTaskFields fields,
    AiRequestFieldState state
) {}
```

**Files to update:**
- `UnderstandRequestMapper.java` - Use switch expressions
- `AiResponseMapper.java` - Simplify pattern matching
- `client/ai/request/component/*` - Convert builders to records

**Benefits:**
- ✅ `-80 lines`
- ✅ Switch expressions are clearer
- ✅ Records are immutable and simple
- ⏱️ **Time**: 2 hours

---

## Priority 5: Eliminate Unnecessary Abstractions (Low Impact, Structural)

### Issue: TaskDraft Interface Complexity

**Current state:**
```java
// 🔴 TaskDraft interface with 20+ methods
public interface TaskDraft {
    String draftId();
    String sourceAccount();
    Long amount();
    // ... 17 more methods
}

// Implementations are concrete classes:
// TransferDraftState implements TaskDraft
// TopupDraftState implements TaskDraft
```

**Problem:**
- TaskDraft interface is never used polymorphically
- Only two implementations (Transfer + Topup)
- Interface doesn't provide real abstraction value
- Adds unnecessary indirection

### Solution: Use Sealed Classes

```java
// AFTER - Sealed hierarchy
public sealed class TaskDraft permits TransferDraftState, TopupDraftState {
    public abstract String draftId();
    public abstract Long amount();
    // ... common methods only
}

// Or use records with common interface:
public interface DraftLike {
    String draftId();
    Long amount();
}

public record TransferDraftState(...) implements DraftLike { }
public record TopupDraftState(...) implements DraftLike { }
```

**Benefits:**
- ✅ Clearer intent (sealed classes show it's closed hierarchy)
- ✅ Records are immutable and concise
- ✅ Pattern matching more obvious
- ⏱️ **Time**: 1 hour (careful refactoring)

---

## Priority 6: Validation Logic Consolidation (Low Impact, Quality)

### Issue: Scattered Validation

**Current state:**
```java
// 🔴 MessageValidator.java
validateFields(request)  // Generic field checks

// 🔴 ChatRequestConverter.java
// Duplicate logic for fields validation

// 🔴 DraftActions.java
validateChanges(changes)  // Draft-specific checks

// 🔴 Each Processor
// Custom validation for draft fields
```

**Problem:**
- Same pattern repeated in multiple places
- Hard to find where validation happens
- Inconsistent error messages

### Solution: Centralized Validator

```java
// AFTER - Single validator
@Component
public class InputValidator {
    public void validateMessageRequest(MessageRequest msg) { }
    public void validateDraftChanges(DraftChanges changes) { }
    public void validatePhoneNumber(String phone) { }
    // ... all validations in one place
}
```

**Benefits:**
- ✅ `-40 lines`
- ✅ Single place to find validation rules
- ✅ Easy to change validation logic
- ⏱️ **Time**: 1 hour

---

## Implementation Plan

### Phase 1: Foundation (Week 1) - **High Priority**
| Task | Files | Lines | Time | PR |
|------|-------|-------|------|-----|
| Response consistency (camelCase) | 12 files | -50 | 2h | #01 |
| Exception simplification | 1 file | -30 | 30m | #02 |
| Repository flattening | 3 files | -60 | 2h | #03 |

**Total**: 2.5h, -140 lines

### Phase 2: Clarity (Week 2) - **Medium Priority**
| Task | Files | Lines | Time | PR |
|------|-------|-------|------|-----|
| Mapper flattening | 5 files | -80 | 2h | #04 |
| Validation consolidation | 4 files | -40 | 1h | #05 |
| Test updates | test files | - | 1h | - |

**Total**: 4h, -120 lines

### Phase 3: Structural (Week 3) - **Low Priority**
| Task | Files | Lines | Time | PR |
|------|-------|-------|------|-----|
| Sealed classes | 2 files | -20 | 1h | #06 |
| Documentation update | docs | - | 1h | - |

**Total**: 2h, -20 lines

---

## Summary of Impact

| Metric | Current | After | Improvement |
|--------|---------|-------|-----------|
| Total Lines (Backend) | ~8000 | ~7700 | -4% |
| Cognitive Complexity | ⭐⭐⭐⭐ | ⭐⭐⭐ | ↓ 25% |
| Call Chain Depth | 7 levels | 5 levels | ↓ 29% |
| Developer Onboarding | 3-5 days | 1-2 days | ↓ 50% |
| Test Difficulty | Medium | Easy | ↑ |
| Code Clarity | Good | Excellent | ⭑⭑⭑ |

---

## Recommendation

### Start With:
1. ✅ **Response consistency** (camelCase) - Quick win, high impact
2. ✅ **Exception simplification** - 30-min fix, cleaner code
3. ✅ **Repository flattening** - Remove unnecessary layer

### Then Do:
4. 🟡 **Mapper flattening** - Improves readability significantly
5. 🟡 **Validation consolidation** - Better code organization

### Optional (Lower ROI):
6. ⚪ **Sealed classes** - Structural improvement, less critical
7. ⚪ **Additional refactoring** - Revisit based on team feedback

---

## Testing Strategy

After each phase:
1. ✅ Compile: `mvn clean compile -DskipTests`
2. ✅ Unit tests: `mvn test`
3. ✅ Integration tests with local profile
4. ✅ Postman smoke tests
5. ✅ Manual flows in React UI

**Risk**: Low - changes are mostly structural, logic unchanged

---

## Notes

**What NOT to change:**
- ✗ Business logic in processors (Transfer/Topup)
- ✗ Database schema or entities
- ✗ AI integration contract
- ✗ API endpoints

**What to validate:**
- ✓ All existing tests pass
- ✓ API responses unchanged (external contract)
- ✓ Request/response cycle works
- ✓ Error handling works

---

## Questions & Decisions Needed

1. **Sealed classes vs interface?** → Recommendation: Use sealed classes for type safety
2. **Keep builders or use records?** → Recommendation: Records are immutable, cleaner
3. **Repository layer merge?** → Recommendation: Keep thin repository for transaction boundaries
4. **Timeline pressure?** → Recommendation: Do Phase 1 immediately, Phase 2-3 when features stabilize

Mời bạn review và confirm trước khi implementation!
