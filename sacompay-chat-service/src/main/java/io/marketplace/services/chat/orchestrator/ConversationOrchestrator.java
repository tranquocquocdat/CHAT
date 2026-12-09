package io.marketplace.services.chat.orchestrator;

import io.marketplace.services.chat.client.ai.AiClient;
import io.marketplace.services.chat.client.ai.AiClient.Answer;
import io.marketplace.services.chat.client.ai.mapper.AiResponseMapper;
import io.marketplace.services.chat.client.ai.mapper.AiResponseMapper.Control;
import io.marketplace.services.chat.common.constant.AiImageStatus;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.feature.shared.TaskDraft;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.orchestrator.handler.ConversationHandler;
import io.marketplace.services.chat.orchestrator.handler.DraftLifecycleHandler;
import io.marketplace.services.chat.orchestrator.intent.IntentContext;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class ConversationOrchestrator {
    private final AiClient aiClient;
    private final ConversationHandlerRegistry conversationHandlerRegistry;
    private final MessageService messageService;
    private final ConversationDecisionResolver conversationDecisionResolver;
    private final DraftLifecycleHandler draftLifecycleHandler;

    public ProcessedTurn process(
            String customerId, String turn, MessageRequest input, TaskDraft previous) {
        return process(customerId, turn, input, previous, List.of());
    }

    public ProcessedTurn process(
            String customerId,
            String turn,
            MessageRequest input,
            TaskDraft previous,
            List<ChatMessage> history) {

        TaskDraft active = ConversationDecisionResolver.isOpen(previous) ? previous : null;
        Answer answer = aiClient.understand(turn, input, active, history);
        if (answer.failed()) {
            return ProcessedTurn.builder()
                    .draft(previous)
                    .text(messageService.getMessage("ai.analysis_failed"))
                    .build();
        }
        Control output = AiResponseMapper.control(answer.body());
        if (output.promptAttack()) {
            return ProcessedTurn.builder()
                    .draft(previous)
                    .text(messageService.getMessage("ai.prompt_attack"))
                    .build();
        }
        if (input.getImage() != null && output.imageStatus() != AiImageStatus.OK) {
            return ProcessedTurn.builder()
                    .draft(previous)
                    .text(messageService.getMessage("service.image_after_failures"))
                    .build();
        }

        ConversationHandler handler =
                conversationHandlerRegistry.find(output.intent()).orElse(null);
        if (handler == null) {
            return ProcessedTurn.builder()
                    .draft(previous)
                    .text(messageService.getMessage("greeting.welcome"))
                    .build();
        }
        IntentContext context =
                IntentContext.builder()
                        .customerId(customerId)
                        .message(input)
                        .previousDraft(previous)
                        .analysis(answer.body())
                        .build();

        ProcessedTurn result;
        if (handler.draftType() == null) {
            result = handler.handle(context);
        } else {
            ConversationDecision decision =
                    conversationDecisionResolver.resolve(handler.draftType(), context);
            context = context.toBuilder().decision(decision).build();
            result =
                    switch (decision.action()) {
                        case CREATE_DRAFT, UPDATE_DRAFT -> handler.handle(context);
                        case CANCEL_DRAFT, KEEP_DRAFT -> draftLifecycleHandler.handle(context);
                    };
        }

        if (active != null
                && result.draft() != null
                && !active.draftId().equals(result.draft().draftId())) {
            return result.closingPrevious();
        }
        return result;
    }
}
