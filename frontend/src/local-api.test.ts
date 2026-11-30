import { afterEach, expect, it, vi } from 'vitest';
import { createApi } from './api';
afterEach(() => vi.unstubAllGlobals());
it('uses the camelCase Mobile contract at the HTTP boundary', async () => {
 const fetcher = vi.fn(async (_url: RequestInfo | URL, _init?: RequestInit) => new Response(JSON.stringify({chatId: 'c1', messages: []}), {status: 200}));
 vi.stubGlobal('fetch', fetcher);
 await createApi('alice').post('c1', {clientMessageId:'m1', type:'IMAGE', image:{mediaType:'image/png',dataBase64:'abc'}});
 expect(JSON.parse(fetcher.mock.calls[0]?.[1]?.body as string)).toEqual({clientMessageId:'m1',type:'IMAGE',image:{mediaType:'image/png',dataBase64:'abc'}});
 const headers = fetcher.mock.calls[0][1]?.headers as Record<string, string>;
 expect(headers['X-LanguageCode']).toBe('vi');
 expect(headers['X-TraceId']).toMatch(/^[0-9a-f-]{36}$/);
 expect(headers['X-Nonce']).toMatch(/^[0-9a-f-]{36}$/);
 expect(headers['X-DeviceId']).toBeTruthy();
 expect(headers.Signature).toBe('demo-not-signed');
});
