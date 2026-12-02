export const MESSAGE_TYPE = {
  TEXT: 'TEXT',
  IMAGE: 'IMAGE',
  ACTION: 'ACTION',
} as const;
export const MESSAGE_ROLE = { USER: 'USER', SAMI: 'SAMI', TRANSFER_SYSTEM: 'TRANSFER_SYSTEM', TOPUP_SYSTEM: 'TOPUP_SYSTEM' } as const;
export const DRAFT_STATUS = {
  INPUT: 'PENDING_INPUT',
  CONFIRM: 'PENDING_CONFIRM',
} as const;
export const TASK_TYPE = { TRANSFER: 'transfer.domestic', TOPUP: 'mobile.topup' } as const;
export const ACTION_TYPE = { EDIT: 'EDIT_DRAFT' } as const;
export const CHAT_LIMITS = {
  TEXT: 500,
  REFERENCE: 190,
  IMAGE_BYTES: 2 * 1024 * 1024,
  REQUEST_TIMEOUT_MS: 25_000,
  HISTORY_PAGE_SIZE: 2,
} as const;
export const CHAT_API = { PREFIX: '/sami/v1', CHATS: '/chats', JSON: 'application/json' } as const;
