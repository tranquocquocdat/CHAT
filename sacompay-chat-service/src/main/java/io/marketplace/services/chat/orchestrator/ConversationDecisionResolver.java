package io.marketplace.services.chat.orchestrator;

import io.marketplace.services.chat.client.ai.mapper.AiResponseMapper;
import io.marketplace.services.chat.client.ai.mapper.AiResponseMapper.Control;
import io.marketplace.services.chat.common.constant.*;
import io.marketplace.services.chat.common.constant.AiChangeType;
import io.marketplace.services.chat.common.constant.AiRelation;
import io.marketplace.services.chat.feature.shared.TaskDraft;
import io.marketplace.services.chat.orchestrator.intent.IntentContext;

import org.springframework.stereotype.Component;

@Component
public class ConversationDecisionResolver {
    public ConversationDecision resolve(TaskType target, IntentContext context) {
        TaskDraft previous = isOpen(context.previousDraft()) ? context.previousDraft() : null;
        Control control = AiResponseMapper.control(context.analysis());
        AiChangeType change = control.changeType();
        AiRelation relation = control.relation();
        boolean differentTask = previous != null && previous.taskType() != target;

        if (change == AiChangeType.CANCEL) {
            if (previous == null) {
                return new ConversationDecision(
                        ConversationAction.KEEP_DRAFT, "draft.no_active_draft");
            }
            if (differentTask) {
                return new ConversationDecision(ConversationAction.KEEP_DRAFT, "transfer.cancel");
            }
            return new ConversationDecision(ConversationAction.CANCEL_DRAFT, "transfer.cancelled");
        }
        if (change == AiChangeType.NONE || (relation == AiRelation.OTHER && !differentTask)) {
            return new ConversationDecision(
                    ConversationAction.KEEP_DRAFT, "validation.missing_info");
        }

        if (differentTask) {
            return new ConversationDecision(ConversationAction.CREATE_DRAFT, null);
        }

        if (previous == null) {
            if (relation == AiRelation.CONTINUE
                    && !AiResponseMapper.hasNewData(
                            target, context.analysis(), context.message())) {
                return new ConversationDecision(
                        ConversationAction.KEEP_DRAFT, "validation.missing_info");
            }
            return new ConversationDecision(ConversationAction.CREATE_DRAFT, null);
        }
        if (change == AiChangeType.NEW_RECIPIENT
                || (relation == AiRelation.NEW && change != AiChangeType.CORRECTION)) {
            return new ConversationDecision(ConversationAction.CREATE_DRAFT, null);
        }
        return new ConversationDecision(ConversationAction.UPDATE_DRAFT, null);
    }

    public static boolean isOpen(TaskDraft draft) {
        return draft != null
                && (DraftStatus.PENDING_INPUT.name().equals(draft.status())
                        || DraftStatus.PENDING_CONFIRM.name().equals(draft.status()));
    }
}
