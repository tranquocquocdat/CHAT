export type Bank = { code: string; name: string };
export type ChatConfig = { image_enabled: boolean; image_limit_bytes: number; text_limit: number };
export type DraftChanges = {
  phone_number?: string;
  bank_code?: string;
  account_no?: string;
  amount?: number;
  reference?: string;
  source_account_ref?: string;
};
export type SourceAccountOption = { ref: string; display: string; balance: number };
type DraftBase = {
  draft_id: string;
  version: number;
  status: 'PENDING_INPUT' | 'PENDING_CONFIRM';
  source_account: { ref: string; display: string } | null;
  amount: number | null;
  missing_fields: string[];
};
export type TopupDraft = DraftBase & {
  task_type: 'mobile.topup';
  phone_number: string | null;
  provider_code: string | null;
  provider_name: string | null;
  fee: number;
  total_amount: number | null;
};
export type TransferDraftData = DraftBase & {
  task_type: 'transfer.domestic';
  target_bank: Bank | null;
  target_account: string | null;
  beneficiary_name: string | null;
  transfer_content: string | null;
};
export type Draft = TransferDraftData;
export type TaskDraft = TransferDraftData | TopupDraft;

type MessageBase = {
  message_id: string;
  sequence: number;
  created_at: string;
  text?: string;
  attachment?: { media_type: string };
};
export type ChatMessage = MessageBase & (
  | { role: 'USER'; client_msg_id?: string; draft?: null }
  | { role: 'SAMI'; client_msg_id?: never; draft: TaskDraft | null }
) & {
  /** Browser-only delivery state and image preview; never sent by Chat API. */
  local_image?: string;
  delivery?: 'sending' | 'waiting' | 'failed' | 'sent';
};
export type SendInput = {
  type: 'TEXT' | 'IMAGE' | 'ACTION';
  text?: string;
  image?: { media_type: 'image/png' | 'image/jpeg'; data_base64: string };
  action?: { type?: 'EDIT_DRAFT'; draft_id: string; version: number; changes: DraftChanges };
};
export type SendPayload = SendInput & { client_msg_id: string; language: 'vi' };
export type OpenResponse = { chat_id: string; messages: ChatMessage[]; config?: ChatConfig };
export type HistoryPage = { items: ChatMessage[]; next_cursor: string | null; has_more: boolean };
export type PostResponse = { chat_id: string; messages: ChatMessage[] };
