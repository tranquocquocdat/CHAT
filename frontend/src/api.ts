import { CHAT_ERROR_CODE } from './error-codes';
import { CHAT_API, CHAT_LIMITS } from './constants';
import { ApiError, type ChatApi } from './chat-state';
import type { HistoryPage, OpenResponse, PostResponse } from './types';
import { createRemoteApi } from './remote-api';
import { demoRequestHeaders } from './request-headers';

export function createApi(identity: string): ChatApi {
  if (import.meta.env.VITE_CHAT_MODE === 'remote') return createRemoteApi();
  async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
    const result = await fetch(`${CHAT_API.PREFIX}${path}`, {
      ...init,
      headers: demoRequestHeaders(identity),
      signal: AbortSignal.timeout(CHAT_LIMITS.REQUEST_TIMEOUT_MS),
    });
    if (!result.ok) {
      const body = (await result.json().catch(() => ({}))) as {
        errors?: {code: string; message: string; showMessage: boolean}[];
      };
      const error = body.errors?.[0];
      throw new ApiError(
        result.status,
        error?.code || 'HTTP_ERROR',
        error?.showMessage && error.message ? error.message : `Không thể xử lý yêu cầu (${result.status}).`,
        result.status >= 500 || result.status === 408 || result.status === 429
          || error?.code === CHAT_ERROR_CODE.TURN_IN_PROGRESS || error?.code === CHAT_ERROR_CODE.TRANSACTION_NOT_FINAL,
      );
    }
    return result.status === 204 ? (undefined as T) : (result.json() as Promise<T>);
  }
  return {
    create: () => request<OpenResponse>(CHAT_API.CHATS, { method: 'POST', body: '{}' }),
    post: (chatId, payload) =>
      request<PostResponse>(`/chats/${encodeURIComponent(chatId)}/messages`, {
        method: 'POST',
        body: JSON.stringify(payload),
      }),
    editDraft: (chatId, draftId, payload) => request<PostResponse>(`/chats/${encodeURIComponent(chatId)}/drafts/${encodeURIComponent(draftId)}`, { method: 'PATCH', body: JSON.stringify(payload) }),
    syncTransactionResult: (chatId, draftId, payload) => request<PostResponse>(`/chats/${encodeURIComponent(chatId)}/drafts/${encodeURIComponent(draftId)}/result`, { method: 'POST', body: JSON.stringify(payload) }),
    history: (chatId, cursor) =>
      request<HistoryPage>(
        `/chats/${encodeURIComponent(chatId)}/messages?${new URLSearchParams({ limit: String(CHAT_LIMITS.HISTORY_PAGE_SIZE), ...(cursor ? { before: cursor } : {}) })}`,
      ),
    close: (chatId) => request<void>(`/chats/${encodeURIComponent(chatId)}`, { method: 'DELETE' }),
  };
}
