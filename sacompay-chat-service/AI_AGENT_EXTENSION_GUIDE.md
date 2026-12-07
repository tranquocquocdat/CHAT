# 🤖 Hướng Dẫn Thêm AI Agent Feature

**Mục tiêu**: Thêm tính năng AI Agent có thể xử lý các tác vụ phức tạp, multi-step workflows, và autonomous decision making.

**Thời gian ước tính**: 2-3 ngày

---

## 🎯 Yêu Cầu Nghiệp Vụ

### AI Agent Có Thể:
1. **Autonomous Actions**: Tự động thực hiện nhiều bước mà không cần user confirm từng bước
2. **Tool Calling**: Gọi các external tools/APIs
3. **Memory**: Nhớ context của conversation
4. **Planning**: Lập kế hoạch multi-step để đạt mục tiêu
5. **Reasoning**: Suy luận và ra quyết định

### Ví Dụ Use Cases:
- "Giúp tôi kiểm tra số dư tất cả tài khoản và đề xuất cách phân bổ tiền"
- "Tìm các hóa đơn sắp đến hạn và tự động thanh toán"
- "Phân tích chi tiêu tháng này và đưa ra lời khuyên tiết kiệm"

---

## 🏗️ Kiến Trúc Mở Rộng

### 1. Thêm Agent Intent & Task Type

```java
// common/constant/TaskType.java
public enum TaskType {
    TRANSFER,
    TOPUP,
    AI_AGENT;  // ← New type
}

// common/constant/AiContract.java
public final class AiContract {
    public static final String INTENT_TRANSFER = "transfer.domestic";
    public static final String INTENT_TOPUP = "mobile.topup";
    public static final String INTENT_AGENT = "agent.autonomous";  // ← New intent
}
```

---

## 📁 Cấu Trúc Thư Mục Mới

```
feature/
└── agent/
    ├── AgentHandler.java              ← ConversationHandler implementation
    ├── AgentOrchestrator.java         ← Multi-step orchestration
    ├── AgentProcessor.java            ← Main processing logic
    ├── AgentDraftState.java           ← State management
    ├── AgentMemory.java               ← Conversation memory
    ├── tool/
    │   ├── AgentTool.java             ← Tool interface
    │   ├── BalanceCheckTool.java      ← Check balance
    │   ├── TransactionHistoryTool.java ← Get history
    │   ├── BillFinderTool.java        ← Find upcoming bills
    │   └── ToolRegistry.java          ← Auto-register tools
    ├── planner/
    │   ├── AgentPlanner.java          ← Plan multi-step workflows
    │   ├── ExecutionPlan.java         ← Plan representation
    │   └── PlanStep.java              ← Individual step
    └── executor/
        ├── StepExecutor.java          ← Execute plan steps
        └── ExecutionResult.java       ← Result with reasoning
```

---

## 🔧 Implementation Step-by-Step

### Step 1: Tạo Agent Handler (15 phút)

```java
package io.marketplace.services.chat.feature.agent;

import io.marketplace.services.chat.common.constant.AiContract;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.model.ProcessedTurn;
import io.marketplace.services.chat.orchestrator.handler.ConversationHandler;
import io.marketplace.services.chat.orchestrator.intent.IntentContext;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AgentHandler implements ConversationHandler {
    private final AgentOrchestrator orchestrator;

    @Override
    public String intent() {
        return AiContract.INTENT_AGENT;
    }

    @Override
    public TaskType draftType() {
        return TaskType.AI_AGENT;
    }

    @Override
    public ProcessedTurn handle(IntentContext context) {
        return orchestrator.process(
            context.customerId(),
            context.message(),
            context.previousDraft() instanceof AgentDraftState draft ? draft : null,
            context.analysis()
        );
    }
}
```

**✅ Benefit**: Handler tự động được registry nhận diện!

---

### Step 2: Tạo Agent Draft State (20 phút)

```java
package io.marketplace.services.chat.feature.agent;

import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.model.DraftProgress;
import io.marketplace.services.chat.model.TaskDraft;
import io.marketplace.services.chat.feature.agent.planner.ExecutionPlan;

import lombok.Data;
import lombok.experimental.SuperBuilder;

import java.util.ArrayList;
import java.util.List;

@Data
@SuperBuilder
public class AgentDraftState implements TaskDraft {
    private String draftId;
    private int version;
    private String status;
    private DraftProgress progress;

    // Agent-specific fields
    private String goal;                      // User's goal in natural language
    private ExecutionPlan plan;               // Multi-step execution plan
    private int currentStep;                  // Current step index
    private List<String> executedActions;     // History of actions
    private AgentMemory memory;               // Conversation memory
    private boolean requiresConfirmation;     // Before executing actions

    @Override
    public TaskType taskType() {
        return TaskType.AI_AGENT;
    }

    @Override
    public AgentDraftState copy() {
        return AgentDraftState.builder()
            .draftId(draftId)
            .version(version)
            .status(status)
            .progress(progress)
            .goal(goal)
            .plan(plan)
            .currentStep(currentStep)
            .executedActions(new ArrayList<>(executedActions))
            .memory(memory.copy())
            .requiresConfirmation(requiresConfirmation)
            .build();
    }

    @Override
    public TaskDraft withVersion(int newVersion) {
        var copy = copy();
        copy.setVersion(newVersion);
        return copy;
    }
}
```

---

### Step 3: Tạo Agent Tools (30 phút)

```java
// Tool Interface
package io.marketplace.services.chat.feature.agent.tool;

public interface AgentTool {
    String name();
    String description();
    ToolResult execute(ToolInput input);
}

// Tool Result
public record ToolResult(
    boolean success,
    String output,
    String reasoning
) {}

// Tool Input
public record ToolInput(
    String customerId,
    Map<String, Object> parameters
) {}

// Example: Balance Check Tool
@Component
public class BalanceCheckTool implements AgentTool {
    private final BankingData banking;

    @Autowired
    public BalanceCheckTool(BankingData banking) {
        this.banking = banking;
    }

    @Override
    public String name() {
        return "check_balance";
    }

    @Override
    public String description() {
        return "Check balance of customer's accounts. Returns list of accounts with current balance.";
    }

    @Override
    public ToolResult execute(ToolInput input) {
        try {
            var accounts = banking.sources(input.customerId());
            var balances = accounts.stream()
                .map(a -> String.format("%s: %,d VND", a.accountNo(), a.balance()))
                .collect(Collectors.joining("\n"));

            return new ToolResult(
                true,
                balances,
                "Successfully retrieved balances for " + accounts.size() + " accounts"
            );
        } catch (Exception e) {
            return new ToolResult(false, null, "Failed to check balance: " + e.getMessage());
        }
    }
}

// Tool Registry (Auto-discover all tools)
@Component
public class ToolRegistry {
    private final Map<String, AgentTool> tools;

    public ToolRegistry(List<AgentTool> allTools) {
        this.tools = allTools.stream()
            .collect(Collectors.toMap(AgentTool::name, t -> t));
    }

    public Optional<AgentTool> findTool(String name) {
        return Optional.ofNullable(tools.get(name));
    }

    public List<String> availableTools() {
        return new ArrayList<>(tools.keySet());
    }

    public String toolDescriptions() {
        return tools.values().stream()
            .map(t -> t.name() + ": " + t.description())
            .collect(Collectors.joining("\n"));
    }
}
```

**✅ Benefit**: Thêm tool mới chỉ cần implement `AgentTool` interface!

---

### Step 4: Tạo Agent Planner (45 phút)

```java
package io.marketplace.services.chat.feature.agent.planner;

import io.marketplace.services.chat.client.ai.AiClient;
import io.marketplace.services.chat.feature.agent.tool.ToolRegistry;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class AgentPlanner {
    private final AiClient ai;
    private final ToolRegistry toolRegistry;

    /**
     * Create a multi-step execution plan based on user's goal
     */
    public ExecutionPlan createPlan(String goal, String customerId) {
        // Prompt AI to create plan
        var prompt = buildPlanningPrompt(goal, toolRegistry.toolDescriptions());
        var response = ai.generatePlan(prompt);

        // Parse AI response into structured plan
        return parsePlan(response);
    }

    private String buildPlanningPrompt(String goal, String availableTools) {
        return """
            User Goal: %s

            Available Tools:
            %s

            Create a step-by-step plan to achieve the user's goal.
            Each step should:
            1. Use one of the available tools
            2. Have a clear reasoning
            3. Specify required parameters

            Output format:
            Step 1: [tool_name] - [reasoning]
            Parameters: {...}

            Step 2: [tool_name] - [reasoning]
            Parameters: {...}
            """.formatted(goal, availableTools);
    }

    private ExecutionPlan parsePlan(String aiResponse) {
        // Parse AI response into ExecutionPlan
        // Implementation details...
        return ExecutionPlan.builder()
            .steps(parseSteps(aiResponse))
            .build();
    }
}

// Execution Plan
@Data
@Builder
public class ExecutionPlan {
    private List<PlanStep> steps;
    private String reasoning;

    public boolean hasMoreSteps(int currentStep) {
        return currentStep < steps.size();
    }

    public PlanStep getStep(int index) {
        return steps.get(index);
    }
}

// Plan Step
@Data
@Builder
public class PlanStep {
    private String toolName;
    private Map<String, Object> parameters;
    private String reasoning;
    private boolean requiresConfirmation;
}
```

---

### Step 5: Tạo Step Executor (30 phút)

```java
package io.marketplace.services.chat.feature.agent.executor;

import io.marketplace.services.chat.feature.agent.tool.ToolRegistry;
import io.marketplace.services.chat.feature.agent.tool.ToolInput;
import io.marketplace.services.chat.feature.agent.planner.PlanStep;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class StepExecutor {
    private final ToolRegistry toolRegistry;

    public ExecutionResult execute(PlanStep step, String customerId) {
        // Find the tool
        var tool = toolRegistry.findTool(step.getToolName())
            .orElseThrow(() -> new IllegalArgumentException("Unknown tool: " + step.getToolName()));

        // Execute the tool
        var input = new ToolInput(customerId, step.getParameters());
        var result = tool.execute(input);

        return ExecutionResult.builder()
            .step(step)
            .toolResult(result)
            .completed(result.success())
            .build();
    }
}

@Data
@Builder
public class ExecutionResult {
    private PlanStep step;
    private ToolResult toolResult;
    private boolean completed;
    private String error;
}
```

---

### Step 6: Tạo Agent Orchestrator (60 phút)

```java
package io.marketplace.services.chat.feature.agent;

import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.common.constant.DraftStatus;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.feature.agent.executor.StepExecutor;
import io.marketplace.services.chat.feature.agent.planner.AgentPlanner;
import io.marketplace.services.chat.model.ProcessedTurn;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.utils.Json;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;

@Slf4j
@Component
@RequiredArgsConstructor
public class AgentOrchestrator {
    private final AgentPlanner planner;
    private final StepExecutor executor;
    private final MessageService messages;

    public ProcessedTurn process(
            String customerId,
            MessageRequest input,
            AgentDraftState previous,
            UnderstandResponse ai) {

        // New agent request
        if (previous == null) {
            return createNewAgent(customerId, input, ai);
        }

        // Continue existing agent workflow
        return continueAgent(customerId, input, previous);
    }

    private ProcessedTurn createNewAgent(
            String customerId,
            MessageRequest input,
            UnderstandResponse ai) {

        String goal = extractGoal(input, ai);

        // Create execution plan
        var plan = planner.createPlan(goal, customerId);

        // Create draft
        var draft = AgentDraftState.builder()
            .draftId(Json.id())
            .goal(goal)
            .plan(plan)
            .currentStep(0)
            .executedActions(new ArrayList<>())
            .memory(AgentMemory.empty())
            .requiresConfirmation(true)
            .status(DraftStatus.PENDING_CONFIRM.name())
            .build();

        // Show plan to user for confirmation
        String reply = formatPlanForConfirmation(plan);

        return new ProcessedTurn(draft, reply);
    }

    private ProcessedTurn continueAgent(
            String customerId,
            MessageRequest input,
            AgentDraftState previous) {

        var draft = previous.copy();

        // User confirmed? Execute next step
        if (isUserConfirmation(input)) {
            var step = draft.getPlan().getStep(draft.getCurrentStep());
            var result = executor.execute(step, customerId);

            // Record action
            draft.getExecutedActions().add(formatExecutedAction(step, result));
            draft.setCurrentStep(draft.getCurrentStep() + 1);

            // More steps?
            if (draft.getPlan().hasMoreSteps(draft.getCurrentStep())) {
                String reply = formatStepResult(result) + "\n\n" +
                               formatNextStep(draft.getPlan().getStep(draft.getCurrentStep()));
                return new ProcessedTurn(draft, reply);
            } else {
                // All done!
                draft.setStatus(DraftStatus.COMPLETED.name());
                String reply = messages.getMessage("agent.completed") + "\n\n" +
                               formatFinalSummary(draft);
                return new ProcessedTurn(draft, reply);
            }
        }

        // User wants to cancel
        if (isUserCancellation(input)) {
            draft.setStatus(DraftStatus.CANCELLED.name());
            return new ProcessedTurn(draft, messages.getMessage("agent.cancelled"));
        }

        // User asking for clarification
        String reply = messages.getMessage("agent.waiting_confirmation");
        return new ProcessedTurn(draft, reply);
    }

    private String formatPlanForConfirmation(ExecutionPlan plan) {
        var sb = new StringBuilder();
        sb.append("🤖 Tôi sẽ thực hiện các bước sau:\n\n");

        for (int i = 0; i < plan.getSteps().size(); i++) {
            var step = plan.getSteps().get(i);
            sb.append(String.format("%d. %s\n", i + 1, step.getReasoning()));
        }

        sb.append("\nBạn có muốn tôi tiếp tục không?");
        return sb.toString();
    }

    // Helper methods...
    private String extractGoal(MessageRequest input, UnderstandResponse ai) {
        return input.getText(); // Or extract from AI
    }

    private boolean isUserConfirmation(MessageRequest input) {
        var text = input.getText().toLowerCase();
        return text.contains("có") || text.contains("ok") ||
               text.contains("yes") || text.contains("tiếp tục");
    }

    private boolean isUserCancellation(MessageRequest input) {
        var text = input.getText().toLowerCase();
        return text.contains("không") || text.contains("hủy") ||
               text.contains("cancel") || text.contains("stop");
    }

    private String formatStepResult(ExecutionResult result) {
        return "✅ " + result.getStep().getReasoning() + "\n\n" +
               "Kết quả: " + result.getToolResult().output();
    }

    private String formatNextStep(PlanStep step) {
        return "Bước tiếp theo: " + step.getReasoning() + "\n\nTiếp tục?";
    }

    private String formatExecutedAction(PlanStep step, ExecutionResult result) {
        return step.getToolName() + ": " + result.getToolResult().reasoning();
    }

    private String formatFinalSummary(AgentDraftState draft) {
        var sb = new StringBuilder();
        sb.append("📊 Tóm tắt:\n\n");
        for (var action : draft.getExecutedActions()) {
            sb.append("✓ ").append(action).append("\n");
        }
        return sb.toString();
    }
}
```

---

### Step 7: Thêm i18n Messages (10 phút)

```properties
# messages.properties (Vietnamese)
agent.completed=🎉 Hoàn thành! Tất cả các bước đã được thực hiện.
agent.cancelled=Đã hủy yêu cầu.
agent.waiting_confirmation=Vui lòng xác nhận để tiếp tục, hoặc gõ 'hủy' để dừng lại.
agent.planning_failed=Không thể tạo kế hoạch thực hiện. Vui lòng thử lại.
agent.execution_failed=Lỗi khi thực hiện bước {0}: {1}
agent.tool_not_found=Không tìm thấy công cụ: {0}

# messages_en.properties (English)
agent.completed=🎉 Completed! All steps have been executed.
agent.cancelled=Request cancelled.
agent.waiting_confirmation=Please confirm to continue, or type 'cancel' to stop.
agent.planning_failed=Unable to create execution plan. Please try again.
agent.execution_failed=Error executing step {0}: {1}
agent.tool_not_found=Tool not found: {0}
```

---

## 🔥 Advanced Features

### 1. Agent Memory (Context Retention)

```java
@Data
@Builder
public class AgentMemory {
    private List<MemoryEntry> entries;
    private int maxEntries = 10;

    public void remember(String key, String value) {
        entries.add(new MemoryEntry(key, value, Instant.now()));
        if (entries.size() > maxEntries) {
            entries.remove(0); // Remove oldest
        }
    }

    public Optional<String> recall(String key) {
        return entries.stream()
            .filter(e -> e.key().equals(key))
            .max(Comparator.comparing(MemoryEntry::timestamp))
            .map(MemoryEntry::value);
    }

    public AgentMemory copy() {
        return AgentMemory.builder()
            .entries(new ArrayList<>(entries))
            .maxEntries(maxEntries)
            .build();
    }

    public static AgentMemory empty() {
        return AgentMemory.builder()
            .entries(new ArrayList<>())
            .build();
    }
}

record MemoryEntry(String key, String value, Instant timestamp) {}
```

### 2. Conditional Execution (IF-THEN logic)

```java
@Data
@Builder
public class ConditionalStep extends PlanStep {
    private Condition condition;
    private PlanStep thenStep;
    private PlanStep elseStep;
}

public interface Condition {
    boolean evaluate(AgentDraftState state);
}

// Example: Check balance before transfer
public class BalanceSufficientCondition implements Condition {
    private final long requiredAmount;

    @Override
    public boolean evaluate(AgentDraftState state) {
        var balance = state.getMemory().recall("current_balance");
        return balance.map(Long::parseLong).orElse(0L) >= requiredAmount;
    }
}
```

### 3. Parallel Execution

```java
@Component
public class ParallelStepExecutor {
    @Async
    public CompletableFuture<ExecutionResult> executeAsync(PlanStep step, String customerId) {
        return CompletableFuture.completedFuture(executor.execute(step, customerId));
    }

    public List<ExecutionResult> executeParallel(List<PlanStep> steps, String customerId) {
        var futures = steps.stream()
            .map(step -> executeAsync(step, customerId))
            .toList();

        return futures.stream()
            .map(CompletableFuture::join)
            .toList();
    }
}
```

### 4. Error Recovery & Retry

```java
@Component
public class ResilientStepExecutor {
    private static final int MAX_RETRIES = 3;

    public ExecutionResult executeWithRetry(PlanStep step, String customerId) {
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                var result = executor.execute(step, customerId);
                if (result.isCompleted()) {
                    return result;
                }

                // Exponential backoff
                Thread.sleep(1000 * (long) Math.pow(2, attempt));
            } catch (Exception e) {
                log.warn("Attempt {} failed for step {}", attempt, step.getToolName(), e);
                if (attempt == MAX_RETRIES) {
                    return ExecutionResult.builder()
                        .step(step)
                        .completed(false)
                        .error("Failed after " + MAX_RETRIES + " attempts")
                        .build();
                }
            }
        }
        throw new IllegalStateException("Should not reach here");
    }
}
```

---

## 🧪 Testing

```java
@SpringBootTest
class AgentOrchestratorTest {
    @Autowired
    private AgentOrchestrator orchestrator;

    @MockBean
    private BankingData banking;

    @Test
    void shouldCreatePlanForBalanceCheck() {
        // Given
        var input = MessageRequest.builder()
            .text("Kiểm tra số dư tất cả tài khoản")
            .build();

        when(banking.sources(anyString()))
            .thenReturn(List.of(
                mockAccount("123", 100000L),
                mockAccount("456", 500000L)
            ));

        // When
        var result = orchestrator.process("customer1", input, null, mockAi());

        // Then
        assertThat(result.draft()).isInstanceOf(AgentDraftState.class);
        var draft = (AgentDraftState) result.draft();
        assertThat(draft.getPlan().getSteps()).hasSize(1);
        assertThat(draft.getPlan().getSteps().get(0).getToolName()).isEqualTo("check_balance");
    }
}
```

---

## 📊 Database Schema Extension

```sql
-- Thêm cột cho agent state
ALTER TABLE task_draft ADD COLUMN agent_goal TEXT;
ALTER TABLE task_draft ADD COLUMN agent_plan JSONB;
ALTER TABLE task_draft ADD COLUMN agent_current_step INTEGER DEFAULT 0;
ALTER TABLE task_draft ADD COLUMN agent_memory JSONB;

-- Index for querying agent drafts
CREATE INDEX idx_task_draft_agent
ON task_draft(task_type)
WHERE task_type = 'AI_AGENT';
```

---

## 🚀 Deployment Checklist

- [ ] Add `TaskType.AI_AGENT` enum
- [ ] Add `AiContract.INTENT_AGENT` constant
- [ ] Create `feature/agent/` package structure
- [ ] Implement `AgentHandler` (auto-registers!)
- [ ] Implement agent tools (start with 2-3 basic tools)
- [ ] Implement `AgentPlanner`
- [ ] Implement `StepExecutor`
- [ ] Implement `AgentOrchestrator`
- [ ] Add i18n messages
- [ ] Run database migration
- [ ] Write unit tests
- [ ] Write integration tests
- [ ] Deploy to staging
- [ ] Manual QA testing
- [ ] Deploy to production

---

## 🎯 Phased Rollout Strategy

### Phase 1: MVP (Week 1)
- ✅ Basic agent handler
- ✅ 3 simple tools: check_balance, get_history, find_bills
- ✅ Single-step execution (no planning yet)
- ✅ Manual confirmation required

### Phase 2: Planning (Week 2)
- ✅ Multi-step planning
- ✅ AI-generated plans
- ✅ Sequential execution

### Phase 3: Advanced (Week 3)
- ✅ Agent memory
- ✅ Conditional logic
- ✅ Error recovery
- ✅ Parallel execution

### Phase 4: Polish (Week 4)
- ✅ Performance optimization
- ✅ Monitoring & analytics
- ✅ User feedback integration

---

## 💡 Best Practices

1. **Start Simple**: MVP with 2-3 basic tools
2. **Gradual Complexity**: Add features incrementally
3. **User Confirmation**: Always confirm before executing actions
4. **Clear Communication**: Explain what agent is doing
5. **Error Handling**: Graceful degradation
6. **Logging**: Track all agent actions
7. **Security**: Validate all tool executions
8. **Rate Limiting**: Prevent abuse

---

## 🎉 Kết Luận

**Thêm AI Agent vào hệ thống CỰC KỲ DỄ DÀNG** nhờ kiến trúc hiện tại!

**Lý do:**
- ✅ Handler pattern → Chỉ cần implement interface
- ✅ Plugin architecture → Self-contained feature
- ✅ Tool registry → Auto-discover tools
- ✅ Existing infrastructure → Reuse DB, messaging, etc.

**Thời gian:**
- **MVP**: 2-3 ngày
- **Full feature**: 2-4 tuần

**Effort:**
- **Low effort** thanks to extensible architecture! 🚀
