import { describe, expect, it } from 'vitest';
import { renderToStaticMarkup } from 'react-dom/server';
import { Message } from './ChatPanel';
import type { TopupDraft } from './types';
const draft: TopupDraft = {
 task_type: 'mobile.topup', draft_id: 'topup-1', version: 2,
 status: 'PENDING_INPUT', phone_number: null, provider_code: null,
 provider_name: null, amount: null, fee: 0, total_amount: null,
 source_account: null, missing_fields: ['phone_number', 'amount'],
};
describe('topup chat rendering', () => {
 it.each(['PENDING_INPUT', 'PENDING_CONFIRM'] as const)('renders %s without a draft card or input form', (status) => {
  const html = renderToStaticMarkup(<Message item={{
   message_id: 's1', role: 'SAMI', sequence: 1,
   created_at: '2026-11-30T10:00:00Z', text: 'Sami', draft: {...draft, status},
  }} disabled={false} />);
  expect(html).toContain('Sami');
  expect(html).not.toContain('<form');
  expect(html).not.toContain('<input');
  expect(html).not.toContain('supplement-form');
 });
});
