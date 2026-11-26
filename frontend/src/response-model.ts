import {
  ACTION_TYPE,
  CHAT_LIMITS,
  DRAFT_STATUS,
  MESSAGE_ROLE,
  MESSAGE_TYPE,
} from './constants';
import type { ChatMessage, Draft, DraftChanges, SendInput, TaskDraft } from './types';

export function reviewReady(draft: Draft): boolean {
  return (
    draft.status === DRAFT_STATUS.CONFIRM &&
    draft.missing_fields.length === 0 &&
    typeof draft.amount === 'number' &&
    draft.amount > 0 &&
    !!draft.target_bank &&
    !!draft.target_account &&
    !!draft.beneficiary_name &&
    !!draft.source_account?.ref &&
    !!draft.source_account?.display
  );
}

export type DraftFormValues = Partial<Record<keyof DraftChanges, string>>;

export function supplementInput(draft: Draft, values: DraftFormValues): SendInput | null {
  const original: DraftFormValues = {
    bank_code: draft.target_bank?.code || '',
    account_no: draft.target_account || '',
    amount: draft.amount === null ? '' : String(draft.amount),
    reference: draft.transfer_content || '',
    source_account_ref: draft.source_account?.ref || '',
  };
  const changes: DraftChanges = {};
  for (const key of Object.keys(values) as (keyof DraftChanges)[]) {
    const value = values[key]?.trim();
    if (value === undefined || value === original[key]) continue;
    if (key === 'amount') {
      if (!/^\d+$/.test(value) || !Number.isSafeInteger(Number(value)) || Number(value) <= 0)
        return null;
      if (Number(value) !== draft.amount) changes.amount = Number(value);
    } else if (key === 'account_no') {
      if (!/^(?=.*[0-9])[A-Za-z0-9]{6,34}$/.test(value)) return null;
      changes.account_no = value;
    } else if (key === 'reference') {
      if (value.length > CHAT_LIMITS.REFERENCE) return null;
      changes.reference = value;
    } else {
      if (!value || (key === 'bank_code' && !/^[A-Za-z0-9_-]{1,32}$/.test(value))) return null;
      changes[key] = value;
    }
  }
  return Object.keys(changes).length
    ? {
        type: MESSAGE_TYPE.ACTION,
        action: {
          type: ACTION_TYPE.EDIT,
          draft_id: draft.draft_id,
          version: draft.version,
          changes,
        },
      }
    : null;
}

/** The newest Sami message owns current state, including an explicit null after closure. */
export function activeDraft(messages: ChatMessage[]): TaskDraft | null {
  const latest = messages
    .filter((item) => item.role === MESSAGE_ROLE.SAMI)
    .sort((a, b) => b.sequence - a.sequence || b.message_id.localeCompare(a.message_id))[0];
  return latest?.draft ?? null;
}
