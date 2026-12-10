import { ArrowRight } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router';
import { QueryError } from '../../components/common/QueryError';
import { Reveal } from '../../components/motion/Reveal';
import SpotlightCard from '../../components/motion/SpotlightCard';
import { AssignmentStatusBadge } from '../../components/common/StatusBadges';
import { Button, EmptyState, LoadingBlock, PageHeader } from '../../components/ui';
import { useAssignments } from '../../features/assignments/api';
import { SUBJECT } from '../../lib/constants';
import { formatDate } from '../../lib/format';

export function AssignmentsPage() {
  const [page, setPage] = useState(0);
  const assignments = useAssignments(page);

  return (
    <div className="mx-auto w-full max-w-6xl">
      <PageHeader
        title="Bài Ngữ văn & lộ trình"
        description="Chọn một bài để tiếp tục học, xem tiến độ hoặc nhờ AI chia nhỏ thành các bước."
        action={<Link to="/assignments/new" className="inline-flex min-h-11 items-center justify-center rounded-full bg-accent-700 px-5 py-2 text-[15px] font-medium text-white transition duration-200 ease-apple hover:bg-accent-600 active:scale-[0.97]">＋ Thêm bài tập</Link>}
      />
      {assignments.isPending ? <LoadingBlock /> : assignments.isError ? (
        <QueryError error={assignments.error} onRetry={() => assignments.refetch()} />
      ) : assignments.data.items.length === 0 ? (
        <EmptyState
          title="Chưa có bài tập nào"
          action={<Link to="/assignments/new" className="inline-flex min-h-11 items-center rounded-full bg-accent-700 px-5 py-2 text-[15px] font-medium text-white transition duration-200 ease-apple hover:bg-accent-600 active:scale-[0.97]">Thêm bài tập đầu tiên</Link>}
        >
          Thêm đề bài bằng chữ hoặc tải ảnh/PDF lên để bắt đầu lộ trình học cùng AI.
        </EmptyState>
      ) : (
        <>
          <ul className="grid grid-cols-1 gap-4 lg:grid-cols-2">
            {assignments.data.items.map((assignment, index) => {
              const href = assignment.status === 'DRAFT'
                ? `/assignments/${assignment.id}/confirm`
                : `/assignments/${assignment.id}`;
              const progress = assignment.progress.totalSteps > 0
                ? Math.round((assignment.progress.completedSteps / assignment.progress.totalSteps) * 100)
                : 0;
              return (
                <li key={assignment.id} className="min-w-0">
                  <Reveal index={index} className="h-full">
                  <Link to={href} className="group block h-full rounded-3xl transition duration-300 ease-apple hover:-translate-y-0.5">
                    <SpotlightCard theme="light" spotlightColor="#0071e3" intensity={0.5} className="h-full rounded-3xl p-5">
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <h2 className="line-clamp-2 break-words text-base font-semibold text-gray-900 group-hover:text-accent-800">{assignment.title}</h2>
                        <p className="mt-1 text-sm text-gray-500">{assignment.subject ?? SUBJECT} <span aria-hidden>·</span> Lớp {assignment.grade}</p>
                      </div>
                      <AssignmentStatusBadge status={assignment.status} />
                    </div>
                    <div className="mt-5">
                      <div className="mb-2 flex justify-between text-xs text-gray-500">
                        <span>{assignment.progress.completedSteps}/{assignment.progress.totalSteps} bước hoàn thành</span>
                        <span>{formatDate(assignment.updatedAt)}</span>
                      </div>
                      <div className="h-2 overflow-hidden rounded-full bg-fill" role="progressbar" aria-valuemin={0} aria-valuemax={100} aria-valuenow={progress} aria-label="Tiến độ lộ trình">
                        <div className="h-full rounded-full bg-accent-700 transition-all duration-500 ease-apple" style={{ width: `${progress}%` }} />
                      </div>
                    </div>
                      <p className="mt-4 flex items-center gap-1 text-sm font-semibold text-accent-800">
                        {assignment.status === 'DRAFT' ? 'Kiểm tra đề' : 'Học tiếp'}
                        <ArrowRight aria-hidden className="h-4 w-4 transition group-hover:translate-x-1" />
                      </p>
                    </SpotlightCard>
                  </Link>
                  </Reveal>
                </li>
              );
            })}
          </ul>
          {assignments.data.totalPages > 1 && (
            <nav aria-label="Phân trang bài tập" className="mt-6 flex items-center justify-between rounded-full border border-hairline bg-surface p-2 shadow-apple">
              <Button variant="secondary" disabled={page === 0} onClick={() => setPage((value) => value - 1)}>Trang trước</Button>
              <span className="text-sm text-gray-500">Trang {page + 1} / {assignments.data.totalPages}</span>
              <Button variant="secondary" disabled={page + 1 >= assignments.data.totalPages} onClick={() => setPage((value) => value + 1)}>Trang sau</Button>
            </nav>
          )}
        </>
      )}
    </div>
  );
}
