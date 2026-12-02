import type { ChatMessage } from './types';

/** Same timestamp/ID ordering as the server's keyset cursor. */
export function compareMessages(a: ChatMessage, b: ChatMessage): number {
  return Date.parse(a.createdAt) - Date.parse(b.createdAt)
    || (a.messageId < b.messageId ? -1 : a.messageId > b.messageId ? 1 : 0);
}
