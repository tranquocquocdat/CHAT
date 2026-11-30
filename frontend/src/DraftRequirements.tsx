import { missingFieldHints } from './business-flow';
import type { TaskDraft } from './types';

export function DraftRequirements({ draft }: { draft: TaskDraft }) {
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
        {draft.task_type === 'mobile.topup' ? ' hoặc bổ sung vào form bên dưới.' : ' để bổ sung thông tin.'}
      </p>
    </div>
  );
}
