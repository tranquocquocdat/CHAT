package io.marketplace.services.chat.orchestrator;

import io.marketplace.services.chat.client.ai.AiClient;
import io.marketplace.services.chat.client.ai.mapper.AiResponseMapper;
import io.marketplace.services.chat.common.constant.AiImageStatus;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.feature.shared.TaskDraft;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.orchestrator.handler.DraftLifecycleHandler;
import io.marketplace.services.chat.orchestrator.intent.IntentContext;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class ConversationOrchestrator {
    private final AiClient ai;
    private final ConversationHandlerRegistry handlers;
    private final MessageService messages;
    private final ConversationDecisionResolver decisions;
    private final DraftLifecycleHandler lifecycle;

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

        var active = ConversationDecisionResolver.isOpen(previous) ? previous : null;
        var answer = ai.understand(turn, input, active, history);
        if (answer.failed())
            return ProcessedTurn.builder()
                    .draft(previous)
                    .text(messages.getMessage("ai.analysis_failed"))
                    .build();
        var output = AiResponseMapper.control(answer.body());
        if (output.promptAttack())
            return ProcessedTurn.builder()
                    .draft(previous)
                    .text(messages.getMessage("ai.prompt_attack"))
                    .build();
        if (input.getImage() != null && output.imageStatus() != AiImageStatus.OK)
            return ProcessedTurn.builder()
                    .draft(previous)
                    .text(messages.getMessage("service.image_after_failures"))
                    .build();

        var handler = handlers.find(output.intent()).orElse(null);
        if (handler == null)
            return ProcessedTurn.builder()
                    .draft(previous)
                    .text(messages.getMessage("greeting.welcome"))
                    .build();
        var context =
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
            var decision = decisions.resolve(handler.draftType(), context);
            context = context.toBuilder().decision(decision).build();
            result =
                    switch (decision.action()) {
                        case CREATE_DRAFT, UPDATE_DRAFT -> handler.handle(context);
                        case CANCEL_DRAFT, KEEP_DRAFT -> lifecycle.handle(context);
                    };
        }

        if (active != null
                && result.draft() != null
                && !active.draftId().equals(result.draft().draftId()))
            return result.closingPrevious();
        return result;
    }
}
