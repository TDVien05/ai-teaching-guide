import type { Attachment, ExtractionStatus, PageKind } from '../../lib/api/types';
import { Badge, Button, Spinner } from '../ui';

const STATUS_LABEL: Record<ExtractionStatus, string> = {
  PENDING: 'Đang chờ đọc',
  PROCESSING: 'Đang đọc',
  DONE: 'Đã đọc xong',
  NEEDS_MANUAL_INPUT: 'Cần em gõ lại',
  FAILED: 'Không đọc được',
};

const PAGE_LABEL: Record<PageKind, string> = {
  TEXT: 'chữ',
  SCANNED: 'ảnh scan',
  MIXED: 'chữ + hình',
  IMAGE: 'ảnh chụp',
  EMPTY: 'trang trắng',
};

function statusTone(s: ExtractionStatus) {
  if (s === 'DONE') return 'emerald' as const;
  if (s === 'PENDING' || s === 'PROCESSING') return 'slate' as const;
  return 'amber' as const;
}

function formatSize(bytes: number) {
  return bytes >= 1024 * 1024 ? `${(bytes / 1024 / 1024).toFixed(1)} MB` : `${Math.max(1, Math.round(bytes / 1024))} KB`;
}

export function AttachmentList({
  attachments,
  onDelete,
  deletingId,
}: {
  attachments: Attachment[];
  onDelete?: (id: string) => void;
  deletingId?: string;
}) {
  if (attachments.length === 0) return null;
  return (
    <ul className="flex flex-col gap-2" aria-label="Tệp đã tải lên">
      {attachments.map((a, i) => {
        const busy = a.extractionStatus === 'PENDING' || a.extractionStatus === 'PROCESSING';
        const figures = a.pages.filter((p) => p.hasFigures).length;
        const vision = a.pages.filter((p) => p.textMethod === 'VISION').length;
        return (
          <li key={a.id} className="rounded-lg border border-hairline bg-gray-50 p-3 text-sm">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="font-medium text-gray-800">
                Tệp {i + 1} · {a.mediaType === 'application/pdf' ? `PDF ${a.pageCount ?? ''} trang` : 'Ảnh'} ·{' '}
                {formatSize(a.sizeBytes)}
              </span>
              <span className="flex items-center gap-2">
                {busy && <Spinner small />}
                <Badge tone={statusTone(a.extractionStatus)}>{STATUS_LABEL[a.extractionStatus]}</Badge>
              </span>
            </div>
            {a.pages.length > 0 && (
              <p className="mt-1 text-xs text-gray-600">
                {a.pages.map((p) => `Trang ${p.pageNumber}: ${PAGE_LABEL[p.kind]}`).join(' · ')}
                {vision > 0 && ` · AI đã đọc ${vision} trang ảnh`}
                {figures > 0 && ` · đã mô tả hình ở ${figures} trang`}
              </p>
            )}
            {onDelete && !busy && (
              <div className="mt-2">
                <Button variant="ghost" className="min-h-8 px-2 py-1 text-xs text-rose-700" loading={deletingId === a.id}
                  onClick={() => onDelete(a.id)}>
                  Xoá tệp này
                </Button>
              </div>
            )}
          </li>
        );
      })}
    </ul>
  );
}
