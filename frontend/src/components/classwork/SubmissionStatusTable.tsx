import { CheckCircle2, Circle, Clock, MinusCircle, type LucideIcon } from 'lucide-react';
import { useState } from 'react';
import { useSubmissionStatus } from '../../features/classwork/api';
import type { ClassSubmissionStatus } from '../../lib/api/types';
import { formatDateTime } from '../../lib/format';
import { cn } from '../../lib/utils';
import { Drawer } from '../common/Drawer';
import { QueryError } from '../common/QueryError';
import { Button, LoadingBlock } from '../ui';

interface Status {
  label: string;
  Icon: LucideIcon;
  className: string;
}

/** The server refuses late submissions, so there is no "late" state: a member either submitted or did not. */
function statusOf(row: ClassSubmissionStatus, dueAt: string | null): Status {
  if (row.submittedAt) return { label: 'Đã nộp', Icon: CheckCircle2, className: 'text-[#1d7a36] dark:text-[#6fdc8c]' };
  if (dueAt && new Date(row.joinedAt) > new Date(dueAt)) return { label: 'Vào lớp sau hạn', Icon: MinusCircle, className: 'text-gray-500' };
  if (dueAt && new Date(dueAt).getTime() < Date.now()) return { label: 'Quá hạn', Icon: Clock, className: 'text-[#8a4b00] dark:text-[#ffb340]' };
  return { label: 'Chưa nộp', Icon: Circle, className: 'text-gray-600' };
}

/** Who has and has not submitted one assignment, with the submitted text on request. */
export function SubmissionStatusTable({ classId, assignmentId, dueAt }: { classId: string; assignmentId: string; dueAt: string | null }) {
  const status = useSubmissionStatus(classId, assignmentId);
  const [open, setOpen] = useState<ClassSubmissionStatus | null>(null);
  if (status.isPending) return <LoadingBlock />;
  if (status.isError) return <QueryError error={status.error} onRetry={() => status.refetch()} />;
  if (status.data.length === 0) return <p className="text-sm text-gray-500">Lớp chưa có học sinh nào.</p>;

  const rows = status.data;
  const submitted = rows.filter((row) => row.submittedAt).length;

  return (
    <div className="flex flex-col gap-3">
      <p role="status" className="text-sm font-medium text-gray-900">
        Đã nộp {submitted}/{rows.length} học sinh
        <span className="font-normal text-gray-500"> · chưa nộp {rows.length - submitted}</span>
      </p>
      <div className="overflow-x-auto rounded-lg border border-hairline">
        <table className="w-full min-w-[28rem] text-left text-sm">
          <caption className="sr-only">Tình trạng nộp bài của từng học sinh</caption>
          <thead>
            <tr className="border-b border-hairline bg-fill text-xs text-gray-600">
              <th scope="col" className="px-3 py-2 font-medium">Học sinh</th>
              <th scope="col" className="px-3 py-2 font-medium">Tình trạng</th>
              <th scope="col" className="hidden px-3 py-2 font-medium sm:table-cell">Nộp lúc</th>
              <th scope="col" className="px-3 py-2"><span className="sr-only">Bài làm</span></th>
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => {
              const { label, Icon, className } = statusOf(row, dueAt);
              return (
                  <tr key={row.memberId} className="border-b border-hairline last:border-0">
                    <th scope="row" className="px-3 py-2 font-medium text-gray-900">{row.displayName}</th>
                    <td className="px-3 py-2">
                      <span className={cn('inline-flex items-center gap-1.5 font-medium', className)}>
                        <Icon aria-hidden className="h-4 w-4 shrink-0" /> {label}
                      </span>
                    </td>
                    <td className="hidden px-3 py-2 text-gray-600 sm:table-cell">{formatDateTime(row.submittedAt) || '—'}</td>
                    <td className="px-3 py-2 text-right">
                      {row.content !== null && (
                        <Button variant="secondary" size="sm" aria-label={`Xem bài làm của ${row.displayName}`} onClick={() => setOpen(row)}>
                          Xem bài
                        </Button>
                      )}
                    </td>
                  </tr>
                );
            })}
          </tbody>
        </table>
      </div>
      {open && (
        <Drawer title={`Bài làm · ${open.displayName}`} onClose={() => setOpen(null)}>
          <p className="mb-3 text-sm text-gray-500">Nộp lúc {formatDateTime(open.submittedAt)}</p>
          <p className="whitespace-pre-wrap break-words text-[15px] leading-7 text-gray-800">{open.content}</p>
        </Drawer>
      )}
    </div>
  );
}
