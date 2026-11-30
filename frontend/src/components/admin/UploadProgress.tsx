import { CheckCircle2, Circle, Loader2, XCircle } from 'lucide-react';
import type { LibraryDocument, UploadStep } from '../../lib/api/types';
import { cn } from '../../lib/utils';

const STEP_LABELS: Record<UploadStep, string> = {
  RECEIVE: 'Nhận tệp trên máy chủ',
  CHECK_TYPE: 'Kiểm tra định dạng',
  SAFETY_SCAN: 'Quét sơ bộ mã độc',
  CHECK_PDF: 'Kiểm tra nội dung PDF và số trang',
  STORE: 'Lưu tệp vào kho',
  TRANSCRIBE: 'AI đọc từng trang',
  EXTRACT: 'Trích xuất bài học, văn bản, bài tập',
  BUILD_GRAPH: 'Ghi vào đồ thị tri thức',
};

export function stepLabel(step: UploadStep): string {
  // A step added on the server still shows (as its code) before the label is added here.
  return STEP_LABELS[step] ?? step;
}

/** "trang 12/72" while the AI reads the pages. */
function pageProgress(document: LibraryDocument): string {
  return document.currentStep === 'TRANSCRIBE' && document.pageCount ? ` (trang ${document.pagesRead}/${document.pageCount})` : '';
}

/** One sentence such as "Đang xử lý, xong 5/8 tác vụ: AI đọc từng trang (trang 12/72)". */
export function progressSummary(document: LibraryDocument): string {
  const count = `${document.stepsDone}/${document.steps.length}`;
  const current = document.currentStep ? stepLabel(document.currentStep) + pageProgress(document) : '';
  if (document.status === 'READY') return `Hoàn tất ${count} tác vụ`;
  if (document.status === 'STORED') return `Đã lưu tệp, xong ${count} tác vụ. Chưa có trong đồ thị tri thức`;
  if (document.status === 'FAILED') return `Lỗi sau ${count} tác vụ, tại bước “${current}”`;
  return `Đang xử lý, xong ${count} tác vụ: ${current}`;
}

/** Thin bar showing finished tasks. It does not animate. */
export function ProgressTrack({ done, total, failed = false, label }: { done: number; total: number; failed?: boolean; label: string }) {
  return (
    <div role="progressbar" aria-label={label} aria-valuemin={0} aria-valuemax={total} aria-valuenow={done} className="h-1.5 overflow-hidden rounded-full bg-slate-200">
      <div className={cn('h-full rounded-full', failed ? 'bg-rose-600' : 'bg-teal-600')} style={{ width: `${total ? (done / total) * 100 : 0}%` }} />
    </div>
  );
}

/** What the graph holds once it is built. */
export function GraphResult({ document }: { document: LibraryDocument }) {
  if (!document.graph) return null;
  const { lessons, texts, exercises, dropped } = document.graph;
  return (
    <p className="text-sm text-slate-700">
      Đồ thị tri thức: {lessons} bài học, {texts} văn bản, {exercises} bài tập.
      {dropped > 0 && ` Đã bỏ ${dropped} mục hoặc nhãn không đối chiếu được với trang sách.`}
    </p>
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
          running: { Icon: Loader2, color: 'text-teal-700', text: 'Đang chạy' },
          waiting: { Icon: Circle, color: 'text-slate-300', text: 'Chờ' },
        }[state];
        return (
          <li key={step} className="flex items-center gap-2.5 text-sm">
            <Icon aria-hidden className={cn('h-4 w-4 shrink-0', color, state === 'running' && 'motion-safe:animate-spin')} />
            <span className={cn('flex-1', state === 'waiting' ? 'text-slate-500' : 'text-slate-900')}>
              {index + 1}. {stepLabel(step)}{current && pageProgress(document)}
            </span>
            <span className="text-xs text-slate-500">{text}</span>
          </li>
        );
      })}
    </ol>
  );
}
