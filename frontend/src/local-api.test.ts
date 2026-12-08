import { afterEach, expect, it, vi } from 'vitest';
import { createApi } from './api';
afterEach(() => vi.unstubAllGlobals());
it('reads standard errors and derives retry from HTTP status and error code', async () => {
 vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({errors:[{code:'013.S01.409.02',message:'Please wait.',showMessage:true}]}),{status:409})));
 await expect(createApi('alice').create()).rejects.toMatchObject({code:'013.S01.409.02',message:'Please wait.',retryable:true});
});
it('does not display upstream text when showMessage is false', async () => {
 vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({errors:[{code:'002.S00.500.00',message:'Internal Server Error.',showMessage:false}]}),{status:500})));
 await expect(createApi('alice').create()).rejects.toMatchObject({code:'002.S00.500.00',retryable:true});
 await expect(createApi('alice').create()).rejects.not.toHaveProperty('message','Internal Server Error.');
});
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

it('opens a session without userName in the request body', async () => {
 const fetcher = vi.fn(async (_url: RequestInfo | URL, _init?: RequestInit) => new Response(JSON.stringify({chatId:'c1',messages:[]}), {status:201}));
 vi.stubGlobal('fetch', fetcher);
 await createApi('alice').create();
 expect(JSON.parse(fetcher.mock.calls[0][1]?.body as string)).toEqual({});
});
