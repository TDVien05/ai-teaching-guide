import { useState } from 'react';
import { Link } from 'react-router';
import { QueryError } from '../components/QueryError';
import { AssignmentStatusBadge } from '../components/StatusBadges';
import { Button, EmptyState, LoadingBlock, PageHeader } from '../components/ui';
import { useAssignments } from '../features/assignments/api';
import { UNKNOWN_SUBJECT } from '../lib/constants';
import { formatDate } from '../lib/format';

export function AssignmentsPage() {
  const [page, setPage] = useState(0);
  const assignments = useAssignments(undefined, page);

  return (
    <div className="mx-auto w-full max-w-6xl">
      <PageHeader
        title="Bài tập & lộ trình"
        description="Chọn một bài để tiếp tục học, xem tiến độ hoặc nhờ AI chia nhỏ thành các bước."
        action={<Link to="/assignments/new" className="inline-flex min-h-11 items-center justify-center rounded-xl bg-teal-700 px-4 py-2 text-sm font-semibold text-white shadow-sm transition hover:bg-teal-800">＋ Thêm bài tập</Link>}
      />
      {assignments.isPending ? <LoadingBlock /> : assignments.isError ? (
        <QueryError error={assignments.error} onRetry={() => assignments.refetch()} />
      ) : assignments.data.items.length === 0 ? (
        <EmptyState
          title="Chưa có bài tập nào"
          action={<Link to="/assignments/new" className="inline-flex min-h-11 items-center rounded-xl bg-teal-700 px-4 py-2 text-sm font-semibold text-white hover:bg-teal-800">Thêm bài tập đầu tiên</Link>}
        >
          Thêm đề bài bằng chữ hoặc tải ảnh/PDF lên để bắt đầu lộ trình học cùng AI.
        </EmptyState>
      ) : (
        <>
          <ul className="grid gap-4 lg:grid-cols-2">
            {assignments.data.items.map((assignment) => {
              const href = assignment.status === 'DRAFT'
                ? `/assignments/${assignment.id}/confirm`
                : `/assignments/${assignment.id}`;
              const progress = assignment.progress.totalSteps > 0
                ? Math.round((assignment.progress.completedSteps / assignment.progress.totalSteps) * 100)
                : 0;
              return (
                <li key={assignment.id}>
                  <Link to={href} className="group block h-full rounded-2xl border border-teal-900/10 bg-white p-5 shadow-[0_8px_28px_-24px_rgba(15,78,76,0.45)] transition hover:-translate-y-0.5 hover:border-teal-300 hover:shadow-md">
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <h2 className="truncate text-base font-bold text-slate-900 group-hover:text-teal-800">{assignment.title}</h2>
                        <p className="mt-1 text-sm text-slate-500">{assignment.subject ?? UNKNOWN_SUBJECT} <span aria-hidden>·</span> Lớp {assignment.grade}</p>
                      </div>
                      <AssignmentStatusBadge status={assignment.status} />
                    </div>
                    <div className="mt-5">
                      <div className="mb-2 flex justify-between text-xs text-slate-500">
                        <span>{assignment.progress.completedSteps}/{assignment.progress.totalSteps} bước hoàn thành</span>
                        <span>{formatDate(assignment.updatedAt)}</span>
                      </div>
                      <div className="h-2 overflow-hidden rounded-full bg-teal-50" role="progressbar" aria-valuemin={0} aria-valuemax={100} aria-valuenow={progress} aria-label="Tiến độ lộ trình">
                        <div className="h-full rounded-full bg-gradient-to-r from-teal-500 to-emerald-400 transition-all" style={{ width: `${progress}%` }} />
                      </div>
                    </div>
                  </Link>
                </li>
              );
            })}
          </ul>
          {assignments.data.totalPages > 1 && (
            <nav aria-label="Phân trang bài tập" className="mt-6 flex items-center justify-between rounded-2xl border border-teal-900/10 bg-white p-3">
              <Button variant="secondary" disabled={page === 0} onClick={() => setPage((value) => value - 1)}>Trang trước</Button>
              <span className="text-sm text-slate-500">Trang {page + 1} / {assignments.data.totalPages}</span>
              <Button variant="secondary" disabled={page + 1 >= assignments.data.totalPages} onClick={() => setPage((value) => value + 1)}>Trang sau</Button>
            </nav>
          )}
        </>
      )}
    </div>
  );
}
