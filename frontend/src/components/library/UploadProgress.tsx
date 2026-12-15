import { CheckCircle2, Circle, Loader2, XCircle } from 'lucide-react';
import type { LibraryDocument, UploadStep } from '../../lib/api/types';
import { cn } from '../../lib/utils';

const STEP_LABELS: Record<UploadStep, string> = {
  RECEIVE: 'Nhận tệp trên máy chủ',
  CHECK_TYPE: 'Kiểm tra định dạng',
  SAFETY_SCAN: 'Quét sơ bộ mã độc',
  CHECK_PDF: 'Kiểm tra nội dung PDF và số trang',
  STORE: 'Lưu tệp vào kho',
};

export function stepLabel(step: UploadStep): string {
  // A step added on the server still shows (as its code) before the label is added here.
  return STEP_LABELS[step] ?? step;
}

/** One sentence such as "Đang xử lý, xong 3/5 tác vụ: Kiểm tra nội dung PDF và số trang". */
export function progressSummary(document: LibraryDocument): string {
  const count = `${document.stepsDone}/${document.steps.length}`;
  const current = document.currentStep ? stepLabel(document.currentStep) : '';
  if (document.status === 'READY') return `Hoàn tất ${count} tác vụ`;
  if (document.status === 'FAILED') return `Lỗi sau ${count} tác vụ, tại bước “${current}”`;
  return `Đang xử lý, xong ${count} tác vụ: ${current}`;
}

/** Thin bar showing finished tasks. It does not animate. */
export function ProgressTrack({ done, total, failed = false, label }: { done: number; total: number; failed?: boolean; label: string }) {
  return (
    <div role="progressbar" aria-label={label} aria-valuemin={0} aria-valuemax={total} aria-valuenow={done} className="h-1.5 overflow-hidden rounded-full bg-gray-200">
      <div className={cn('h-full rounded-full', failed ? 'bg-rose-600' : 'bg-accent-600')} style={{ width: `${total ? (done / total) * 100 : 0}%` }} />
    </div>
  );
}

/** Every task of one upload with its state. */
export function UploadTaskList({ document }: { document: LibraryDocument }) {
  return (
    <ol className="space-y-2">
      {document.steps.map((step, index) => {
        const current = step === document.currentStep;
        const state = index < document.stepsDone ? 'done' : current && document.status === 'FAILED' ? 'failed' : current && document.status === 'PROCESSING' ? 'running' : 'waiting';
        const { Icon, color, text } = {
          done: { Icon: CheckCircle2, color: 'text-emerald-600', text: 'Xong' },
          failed: { Icon: XCircle, color: 'text-rose-600', text: 'Lỗi' },
          running: { Icon: Loader2, color: 'text-accent-700', text: 'Đang chạy' },
          waiting: { Icon: Circle, color: 'text-gray-300', text: 'Chờ' },
        }[state];
        return (
          <li key={step} className="flex items-center gap-2.5 text-sm">
            <Icon aria-hidden className={cn('h-4 w-4 shrink-0', color, state === 'running' && 'motion-safe:animate-spin')} />
            <span className={cn('flex-1', state === 'waiting' ? 'text-gray-500' : 'text-gray-900')}>
              {index + 1}. {stepLabel(step)}
            </span>
            <span className="text-xs text-gray-500">{text}</span>
          </li>
        );
      })}
    </ol>
  );
}
