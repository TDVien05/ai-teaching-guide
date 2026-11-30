import { ChevronRight, FileText, Network, Plus, Trash2 } from 'lucide-react';
import { Fragment, useId, useState } from 'react';
import type { Grade, LibraryDocument } from '../../lib/api/types';
import { formatDate } from '../../lib/format';
import { cn } from '../../lib/utils';
import { GraphResult, progressSummary, ProgressTrack, UploadTaskList } from './UploadProgress';

/** One colour per grade so groups are easy to tell apart. The label always carries the meaning too. */
const GRADE_BADGE: Record<Grade, string> = {
  6: 'bg-teal-700',
  7: 'bg-sky-700',
  8: 'bg-violet-700',
  9: 'bg-amber-700',
};

function formatSize(bytes: number): string {
  if (bytes < 1024 * 1024) return `${Math.max(1, Math.round(bytes / 1024))} KB`;
  return `${(bytes / (1024 * 1024)).toLocaleString('vi-VN', { maximumFractionDigits: 1 })} MB`;
}

interface DocumentGroupProps {
  grade: Grade;
  documents: LibraryDocument[];
  deleting: boolean;
  onDelete: (document: LibraryDocument) => void;
  onBuildGraph: (document: LibraryDocument) => void;
  onAdd: (grade: Grade) => void;
}

/** A collapsible list of the documents of one grade. Secondary columns move under the title on small screens. */
export function DocumentGroup({ grade, documents, deleting, onDelete, onBuildGraph, onAdd }: DocumentGroupProps) {
  const [open, setOpen] = useState(true);
  const regionId = useId();
  /** Documents whose task list is shown. */
  const [expanded, setExpanded] = useState<Set<string>>(new Set());

  function toggleTasks(id: string) {
    setExpanded((current) => {
      const next = new Set(current);
      if (!next.delete(id)) next.add(id);
      return next;
    });
  }

  return (
    <section aria-label={`Lớp ${grade}`}>
      <h2>
        <button type="button" aria-expanded={open} aria-controls={regionId} onClick={() => setOpen((value) => !value)} className="flex min-h-10 items-center gap-2 rounded-lg pr-2">
          <ChevronRight aria-hidden className={cn('h-4 w-4 text-slate-400 transition-transform', open && 'rotate-90')} />
          <span className={cn('rounded-md px-2 py-0.5 text-xs font-bold uppercase tracking-wide text-white', GRADE_BADGE[grade])}>Lớp {grade}</span>
          <span className="text-sm text-slate-500">{documents.length}</span>
        </button>
      </h2>
      <div id={regionId} hidden={!open} className="mt-1">
        <table className="w-full table-fixed text-left text-sm">
          <thead>
            <tr className="border-b border-slate-200 text-xs text-slate-500">
              <th scope="col" className="py-2 pl-6 font-medium">Tên tài liệu</th>
              <th scope="col" className="hidden w-24 py-2 font-medium sm:table-cell">Số trang</th>
              <th scope="col" className="hidden w-28 py-2 font-medium lg:table-cell">Dung lượng</th>
              <th scope="col" className="hidden w-28 py-2 font-medium sm:table-cell">Ngày tải</th>
              <th scope="col" className="w-12 py-2"><span className="sr-only">Thao tác</span></th>
            </tr>
          </thead>
          <tbody>
            {documents.map((document) => (
              <Fragment key={document.id}>
              <tr className="border-b border-slate-100 hover:bg-slate-50">
                <td className="py-2.5 pl-6 pr-3">
                  <div className="flex items-start gap-2.5">
                    <FileText aria-hidden className="mt-0.5 h-4 w-4 shrink-0 text-teal-700" />
                    <div className="min-w-0">
                      <p className="break-words font-medium text-slate-900">{document.title}</p>
                      <p className="text-xs text-slate-500 sm:hidden">{document.pageCount ?? '—'} trang · {formatSize(document.sizeBytes)} · {formatDate(document.createdAt)}</p>
                      <button type="button" aria-expanded={expanded.has(document.id)} aria-label={`${progressSummary(document)}. Xem các tác vụ của ${document.title}`} onClick={() => toggleTasks(document.id)} className={cn('mt-1 flex items-center gap-1 rounded text-left text-xs hover:underline', document.status === 'FAILED' ? 'text-rose-700' : document.status === 'PROCESSING' ? 'font-semibold text-teal-800' : 'text-slate-500')}>
                        <ChevronRight aria-hidden className={cn('h-3 w-3 shrink-0', expanded.has(document.id) && 'rotate-90')} />
                        {progressSummary(document)}
                      </button>
                      {document.canBuildGraph && (
                        <button type="button" onClick={() => onBuildGraph(document)} aria-label={`${document.status === 'FAILED' ? 'Thử lại đồ thị tri thức' : 'Đưa vào đồ thị tri thức'}: ${document.title}`} className="mt-1.5 flex min-h-8 items-center gap-1.5 rounded-lg border border-teal-700/30 px-2.5 text-xs font-semibold text-teal-800 hover:bg-teal-50">
                          <Network aria-hidden className="h-3.5 w-3.5" /> {document.status === 'FAILED' ? 'Thử lại' : 'Đưa vào đồ thị tri thức'}
                        </button>
                      )}
                      {document.status === 'PROCESSING' && (
                        <div className="mt-1.5 max-w-xs"><ProgressTrack done={document.stepsDone} total={document.steps.length} label={`Tiến trình của ${document.title}`} /></div>
                      )}
                    </div>
                  </div>
                </td>
                <td className="hidden py-2.5 text-slate-600 sm:table-cell">{document.pageCount ?? '—'}</td>
                <td className="hidden py-2.5 text-slate-600 lg:table-cell">{formatSize(document.sizeBytes)}</td>
                <td className="hidden py-2.5 text-slate-600 sm:table-cell">{formatDate(document.createdAt)}</td>
                <td className="py-2.5 text-right">
                  <button type="button" aria-label={`Xóa ${document.title}`} title={document.status === 'PROCESSING' ? 'Đang xử lý, chưa xóa được' : 'Xóa tài liệu'} disabled={deleting || document.status === 'PROCESSING'} onClick={() => onDelete(document)} className="rounded-lg p-2 text-slate-400 hover:bg-rose-50 hover:text-rose-700 disabled:opacity-40">
                    <Trash2 aria-hidden className="h-4 w-4" />
                  </button>
                </td>
              </tr>
              {expanded.has(document.id) && (
                <tr className="border-b border-slate-100 bg-slate-50/60">
                  <td colSpan={5} className="py-3 pl-12 pr-4">
                    <div className="max-w-md">
                      <UploadTaskList document={document} />
                      {document.errorMessage && <p className={cn('mt-2 text-sm', document.status === 'FAILED' ? 'text-rose-700' : 'text-slate-600')}>{document.errorMessage}</p>}
                      <div className="mt-2"><GraphResult document={document} /></div>
                    </div>
                  </td>
                </tr>
              )}
              </Fragment>
            ))}
          </tbody>
        </table>
        <button type="button" onClick={() => onAdd(grade)} className="ml-4 mt-1 flex min-h-9 items-center gap-2 rounded-lg px-2 text-sm text-slate-500 hover:bg-slate-100 hover:text-slate-900">
          <Plus aria-hidden className="h-4 w-4" /> Thêm tài liệu lớp {grade}
        </button>
      </div>
    </section>
  );
}
