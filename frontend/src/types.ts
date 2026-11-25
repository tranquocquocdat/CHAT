export type ActiveDraft = { draft_id: string; version: number };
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
export type TopupDraft = {
  task_type: 'mobile.topup';
  draft_id: string;
  version: number;
  status: string;
  phone_number: string | null;
  provider_code: string | null;
  provider_name: string | null;
  amount: number | null;
  fee: number;
  total_amount: number | null;
  source_account: { ref: string; display: string } | null;
  missing_fields: string[];
};
/** Exact local Chat API transfer snapshot. Workflow fields stay on the server. */
export type TransferDraftData = {
  draft_id: string;
  version: number;
  status: string;
  source_account: { ref: string; display: string } | null;
  target_bank: Bank | null;
  target_account: string | null;
  beneficiary_name: string | null;
  amount: number | null;
  transfer_content: string | null;
  missing_fields: string[];
};

/** Display hints supplied only by the external Chat adapter, never by local draft DTOs. */
export type RemoteDraftHints = {
  bank_entry?: 'input';
  editable?: boolean;
  review_ready?: boolean;
  field_states?: Record<string, 'missing' | 'filled' | 'verified' | 'warning' | 'error'>;
  sources?: Record<string, string>;
};

export type Draft = TransferDraftData & RemoteDraftHints;

export type Block =
  | { type: 'text'; content: string; tb_code?: string }
  | {
      type: 'notice';
      content: string;
      code?: string;
      tb_code?: string;
      level?: 'info' | 'warning' | 'danger';
    }
  | { type: 'transfer_draft'; draft: Draft }
  | { type: 'topup_draft'; draft: TopupDraft }
  | { type: 'quick_replies'; options: { id: string; label: string; enabled?: boolean }[] }
  | {
      type: 'option_list';
      draft_id: string;
      version: number;
      field?: string;
      options: { ref: string; label: string; detail: string }[];
    }
  | {
      type: 'amount_suggestions';
      draft_id: string;
      version: number;
      values: number[];
      default_value?: number;
    };

export type ChatMessage = {
  message_id: string;
  sequence: number;
  role: 'USER' | 'SAMI';
  created_at: string;
  client_msg_id?: string;
  text?: string;
  attachment?: { media_type: string };
  blocks?: Block[];
  active_draft?: ActiveDraft | null;
  local_image?: string;
  delivery?: 'sending' | 'waiting' | 'failed' | 'sent';
};

export type SendInput = {
  type: 'TEXT' | 'IMAGE' | 'ACTION' | 'QUICK_REPLY';
  quick_reply_id?: string;
  text?: string;
  image?: { media_type: 'image/png' | 'image/jpeg'; data_base64: string };
  action?: (
    | { type?: 'SELECT_OPTION'; option_ref: string }
    | { type: 'EDIT_DRAFT'; changes: DraftChanges }
  ) &
    ActiveDraft;
};
export type SendPayload = SendInput & { client_msg_id: string; language: 'vi' };
export type OpenResponse = {
  chat_id: string;
  phase: string;
  messages: ChatMessage[];
  config?: ChatConfig;
};
export type HistoryPage = { items: ChatMessage[]; next_cursor: string | null; has_more: boolean };
export type PostResponse = {
  chat_id: string;
  turn_id: string;
  phase: string;
  image_enabled?: boolean;
  user_message: ChatMessage;
  assistant_message: ChatMessage;
};
