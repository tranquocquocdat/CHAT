import { expect, it, vi } from 'vitest';
import { ChatController } from './chat-state';
import type { EditDraftPayload, PostResponse, TaskDraft } from './types';

it('retries a typed edit on PATCH with no optimistic USER', async () => {
  const sent: EditDraftPayload[] = [];
  const post = vi.fn();
  const controller = new ChatController({
    create: async () => ({ chatId: 'chat', messages: [] }), post,
    editDraft: async (_chat, _draft, body): Promise<PostResponse> => {
      sent.push(body);
      if (sent.length === 1) throw Error('lost response');
      return { chatId: 'chat', messages: [{ messageId: 'sami', role: 'SAMI', createdAt: new Date().toISOString(), text: 'Updated', draft: null }] };
    },
    syncTransactionResult: vi.fn(),
    close: async () => {}, history: async () => ({ items: [], nextCursor: null, hasMore: false }),
  });
  await controller.open();
  await controller.editDraft({ draftId: 'draft', version: 1, changes: { amount: 100000 } });
  expect(controller.getSnapshot().messages).toHaveLength(0);
  await controller.retry();
  expect(sent[1]).toBe(sent[0]);
  expect(post).not.toHaveBeenCalled();
  expect(controller.getSnapshot().messages).toHaveLength(1);
});

it('merges a result without optimistic USER or navigating to the other active draft', async () => {
  const next: TaskDraft = { draftId:'new',version:1,taskType:'mobile.topup',status:'PENDING_CONFIRM',
    sourceAccount:{ref:'source',display:'Source'},phoneNumber:'0981234567',providerCode:'VIETTEL',providerName:'Viettel',
    amount:100000,fee:0,totalAmount:100000,missingFields:[] };
  const sync = vi.fn(async () => ({ chatId:'chat',messages:[{messageId:'result',role:'SAMI' as const,
    createdAt:new Date().toISOString(),text:'Verified',draft:next,
    transaction:{draftId:'old',executedVersion:1,taskType:'mobile.topup' as const,transactionId:'official',status:'SUCCEEDED' as const,amount:100000,completedAt:null}}] }));
  const controller = new ChatController({ create:async()=>({chatId:'chat',messages:[]}),post:vi.fn(),
    editDraft:vi.fn(),syncTransactionResult:sync,close:async()=>{},history:async()=>({items:[],nextCursor:null,hasMore:false}) });
  await controller.open();
  await controller.syncTransactionResult('old',1,'official');
  expect(controller.getSnapshot().confirmation).toBeNull();
  expect(controller.getSnapshot().messages).toHaveLength(1);
  expect(controller.getSnapshot().messages[0].transaction?.transactionId).toBe('official');
});
