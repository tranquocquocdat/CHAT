import { missingFieldHints } from './business-flow';
import type { TaskDraft } from './types';

export function DraftRequirements({ draft }: { draft: TaskDraft }) {
  if (draft.taskType === 'mobile.topup' &&
      ((draft.missingFields.length === 2 && ['phone_number', 'amount'].every(field => draft.missingFields.includes(field))) ||
       (draft.missingFields.length === 1 && draft.missingFields[0] === 'amount'))) return null;
  // Chat supplies the complete explanation for this case; do not repeat it below.
  if (draft.taskType === 'transfer.domestic' &&
      (['amount', 'account_no', 'bank'].every(field => draft.missingFields.includes(field)) ||
       (draft.missingFields.length === 1 && draft.missingFields[0] === 'amount'))) return null;
  const hints = missingFieldHints(draft);
  if (!hints.length) return null;
  return (
    <div className="draft-requirements" role="note" aria-label="Thông tin cần bổ sung">
      <p>Sami cần thêm thông tin:</p>
      <ul>
        {hints.map((hint) => (
          <li key={hint}>{hint}</li>
        ))}
      </ul>
      <p>
        Quý khách có thể <strong>nhắn lại hoặc gửi ảnh</strong>
        {' để bổ sung thông tin, hoặc chọn lựa chọn được cung cấp.'}
      </p>
    </div>
  );
}
