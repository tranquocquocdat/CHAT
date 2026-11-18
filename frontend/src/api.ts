import { ApiError, type ChatApi } from './chat-state';
import type { HistoryPage, OpenResponse, PostResponse } from './types';
import { createRemoteApi } from './remote-api';

export function createApi(identity: string): ChatApi {
  if (import.meta.env.VITE_CHAT_MODE === 'remote') return createRemoteApi();
  async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
    const result = await fetch(`/sami/v1${path}`, {
      ...init,
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer demo-${identity}` },
      signal: AbortSignal.timeout(25_000),
    });
    if (!result.ok) {
      const error = (await result.json().catch(() => ({}))) as {
        code?: string;
        message?: string;
        retryable?: boolean;
      };
      throw new ApiError(
        result.status,
        error.code || 'HTTP_ERROR',
        error.message || `Không thể xử lý yêu cầu (${result.status}).`,
        error.retryable ?? result.status >= 500,
      );
    }
    return result.status === 204 ? (undefined as T) : (result.json() as Promise<T>);
  }
  return {
    create: () => request<OpenResponse>('/chats', { method: 'POST', body: '{}' }),
    post: (chatId, payload) =>
      payload.type === 'QUICK_REPLY'
        ? Promise.reject(
            new ApiError(
              400,
              'UNSUPPORTED_MESSAGE',
              'Quick reply này chỉ có trên Chat API từ xa.',
              false,
            ),
          )
        : request<PostResponse>(`/chats/${encodeURIComponent(chatId)}/messages`, {
            method: 'POST',
            body: JSON.stringify(payload),
          }),
    history: (chatId, cursor) =>
      request<HistoryPage>(
        `/chats/${encodeURIComponent(chatId)}/messages?${new URLSearchParams({ limit: '2', ...(cursor ? { before: cursor } : {}) })}`,
      ),
    close: (chatId) => request<void>(`/chats/${encodeURIComponent(chatId)}`, { method: 'DELETE' }),
  };
}
