import { expect, it, vi } from 'vitest';
import { ChatController } from './chat-state';
import type { TaskDraft } from './types';

it('confirms topup after three seconds through result and renders the saved system message', async()=>{
  vi.useFakeTimers();
  try {
    const draft:TaskDraft={draftId:'topup',version:2,taskType:'mobile.topup',status:'PENDING_CONFIRM',
      sourceAccount:{ref:'source',display:'Source'},phoneNumber:'0981234567',providerCode:'VIETTEL',providerName:'Viettel',
      amount:100000,fee:0,totalAmount:100000,missingFields:[]};
    const result=vi.fn(async (_chat:string,_draft:string,body:{transactionId:string})=>({chatId:'chat',messages:[{
      messageId:'saved-topup',role:'TOPUP_SYSTEM' as const,createdAt:new Date().toISOString(),text:'Topup successful',draft:null,
      transaction:{draftId:'topup',executedVersion:2,taskType:'mobile.topup' as const,transactionId:body.transactionId,
        status:'SUCCEEDED' as const,amount:100000,completedAt:null,simulated:true},
    }]}));
    const post=vi.fn();
    const controller=new ChatController({create:async()=>({chatId:'chat',messages:[{messageId:'ready',role:'SAMI',createdAt:new Date().toISOString(),draft}]}),
      post,editDraft:vi.fn(),syncTransactionResult:result,close:async()=>{},history:async()=>({items:[],nextCursor:null,hasMore:false})});
    await controller.open();controller.openConfirmation();
    const running=controller.simulateTransaction();
    await vi.advanceTimersByTimeAsync(2999);expect(result).not.toHaveBeenCalled();
    await vi.advanceTimersByTimeAsync(1);await running;
    expect(result).toHaveBeenCalledTimes(1);
    expect(result.mock.calls[0].slice(0,2)).toEqual(['chat','topup']);
    expect(controller.getSnapshot().confirmation).toBeNull();
    expect(controller.getSnapshot().messages.at(-1)?.role).toBe('TOPUP_SYSTEM');
    expect(controller.getSnapshot().messages.at(-1)?.transaction?.status).toBe('SUCCEEDED');
    expect(post).not.toHaveBeenCalled();
  } finally { vi.useRealTimers(); }
});
