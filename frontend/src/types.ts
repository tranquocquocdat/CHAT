export type Bank = { code: string; name: string };
export type ChatConfig = { imageEnabled: boolean; imageLimitBytes: number; textLimit: number };
export type DraftChanges = {
  phoneNumber?: string;
  bankCode?: string;
  accountNo?: string;
  amount?: number;
  reference?: string;
  sourceAccountRef?: string;
};
export type SourceAccountOption = { ref: string; display: string; balance: number };
type DraftBase = {
  draftId: string;
  version: number;
  status: 'PENDING_INPUT' | 'PENDING_CONFIRM';
  sourceAccount: { ref: string; display: string } | null;
  amount: number | null;
  missingFields: string[];
};
export type TopupDraft = DraftBase & {
  taskType: 'mobile.topup';
  phoneNumber: string | null;
  providerCode: string | null;
  providerName: string | null;
  fee: number;
  totalAmount: number | null;
};
export type TransferDraftData = DraftBase & {
  taskType: 'transfer.domestic';
  targetBank: Bank | null;
  targetAccount: string | null;
  beneficiaryName: string | null;
  transferContent: string | null;
};
export type Draft = TransferDraftData;
export type TaskDraft = TransferDraftData | TopupDraft;

type MessageBase = {
  messageId: string;
  sequence: number;
  createdAt: string;
  text?: string;
  attachment?: { mediaType: string };
};
export type ChatMessage = MessageBase & (
  | { role: 'USER'; clientMessageId?: string; draft?: null }
  | { role: 'SAMI'; clientMessageId?: never; draft: TaskDraft | null }
) & {
  /** Browser-only delivery state and image preview; never sent by Chat API. */
  localImage?: string;
  delivery?: 'sending' | 'waiting' | 'failed' | 'sent';
};
export type SendInput = {
  type: 'TEXT' | 'IMAGE' | 'ACTION';
  text?: string;
  image?: { mediaType: 'image/png' | 'image/jpeg'; dataBase64: string };
  action?: { type?: 'EDIT_DRAFT'; draftId: string; version: number; changes: DraftChanges };
};
export type SendPayload = SendInput & { clientMessageId: string; language?: 'vi' | 'en' };
export type OpenResponse = { chatId: string; messages: ChatMessage[]; config?: ChatConfig };
export type HistoryPage = { items: ChatMessage[]; nextCursor: string | null; hasMore: boolean };
export type PostResponse = { chatId: string; messages: ChatMessage[] };
