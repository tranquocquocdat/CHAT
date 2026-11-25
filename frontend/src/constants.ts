/** Stable Chat API values. Keep the wire strings aligned with the backend contract. */
export const CHAT_BLOCK = {
  TEXT: 'text',
  NOTICE: 'notice',
  TRANSFER: 'transfer_draft',
  TOPUP: 'topup_draft',
  OPTIONS: 'option_list',
  AMOUNTS: 'amount_suggestions',
  QUICK_REPLIES: 'quick_replies',
} as const;

export const MESSAGE_TYPE = {
  TEXT: 'TEXT',
  IMAGE: 'IMAGE',
  ACTION: 'ACTION',
  QUICK_REPLY: 'QUICK_REPLY',
} as const;
export const MESSAGE_ROLE = { USER: 'USER', SAMI: 'SAMI' } as const;
export const DRAFT_STATUS = {
  INPUT: 'PENDING_INPUT',
  CONFIRM: 'PENDING_CONFIRM',
  CANCELLED: 'CANCELLED',
} as const;
export const TASK_TYPE = { TRANSFER: 'transfer.domestic', TOPUP: 'mobile.topup' } as const;
export const ACTION_TYPE = { EDIT: 'EDIT_DRAFT', SELECT: 'SELECT_OPTION' } as const;
export const CHAT_PHASE = {
  CHAT: 'CHAT',
  INFO: 'NEED_INFO',
  SELECTION: 'NEED_SELECTION',
  EDIT: 'NEED_EDIT',
  READY: 'ENOUGH_INFO',
} as const;
export const CHAT_LIMITS = {
  TEXT: 500,
  REFERENCE: 190,
  IMAGE_BYTES: 2 * 1024 * 1024,
  REQUEST_TIMEOUT_MS: 25_000,
  HISTORY_PAGE_SIZE: 2,
} as const;
export const CHAT_API = { PREFIX: '/sami/v1', CHATS: '/chats', JSON: 'application/json' } as const;
