import { afterEach, expect, it, vi } from 'vitest';
import { createApi } from './api';

afterEach(()=>vi.unstubAllGlobals());
it('keeps typed edits and result reconciliation on separate routes', async()=>{
  const fetcher=vi.fn(async()=>new Response(JSON.stringify({chatId:'chat',messages:[]}),{status:200}));
  vi.stubGlobal('fetch',fetcher);
  const api=createApi('alice');
  const edit={requestId:crypto.randomUUID(),version:2,changes:{amount:100000}};
  await api.editDraft('chat','draft',edit);
  const result={requestId:crypto.randomUUID(),executedVersion:2,transactionId:'official',status:'SUCCEEDED' as const};
  await api.syncTransactionResult('chat','draft',result);
  const calls=fetcher.mock.calls as unknown as [string,RequestInit][];
  expect(calls[0][0]).toMatch(/\/chats\/chat\/drafts\/draft$/);
  expect(calls[0][1].method).toBe('PATCH');
  expect(JSON.parse(calls[0][1].body as string)).toEqual(edit);
  expect(calls[1][0]).toMatch(/\/chats\/chat\/drafts\/draft\/result$/);
  expect(calls[1][1].method).toBe('POST');
  expect(JSON.parse(calls[1][1].body as string)).toEqual(result);
});
