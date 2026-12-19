import { Check } from 'lucide-react';
import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { QueryError } from '../../components/common/QueryError';
import { ProgressBar } from '../../components/motion/ProgressBar';
import { Reveal } from '../../components/motion/Reveal';
import { AssignmentStatusBadge, StepStatusBadge } from '../../components/common/StatusBadges';
import { Alert, Button, Card, EmptyState, LoadingBlock, PageHeader, buttonVariants } from '../../components/ui';
import { useAssignment, useDeleteAssignment } from '../../features/assignments/api';
import { useCreateRoadmap } from '../../features/roadmaps/api';
import { nextStep } from '../../features/roadmaps/nextStep';
import { ApiError, errorMessage } from '../../lib/api/client';
import { SUBJECT } from '../../lib/constants';
import { formatDate } from '../../lib/format';

export function RoadmapPage() {
  const { id = '' } = useParams();
  const navigate = useNavigate();
  const assignment = useAssignment(id);
  const createRoadmap = useCreateRoadmap(id);
  const deleteAssignment = useDeleteAssignment();
  const [confirmDelete, setConfirmDelete] = useState(false);

  if (assignment.isPending) return <LoadingBlock />;
  if (assignment.isError) return <QueryError error={assignment.error} onRetry={() => assignment.refetch()} />;
  const a = assignment.data;
  const roadmap = a.roadmap;
  const next = roadmap ? nextStep(roadmap.steps) : undefined;
  const hinted = roadmap?.steps.filter((s) => s.hintsRequested > 0) ?? [];

  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        title={a.title}
        description={`${a.subject ?? SUBJECT} · Lớp ${a.grade} · Tạo ngày ${formatDate(a.createdAt)}`}
        action={<AssignmentStatusBadge status={a.status} />}
      />

      <Card>
        <details>
          <summary className="cursor-pointer text-sm font-semibold text-gray-800">Xem đề bài</summary>
          <p className="mt-3 whitespace-pre-wrap text-sm leading-relaxed text-gray-800">
            {a.confirmedPromptText ?? a.draftPromptText}
          </p>
          <Link to={`/assignments/${a.id}/confirm`} className="mt-3 inline-block text-sm font-semibold text-accent-800 underline">
            Sửa đề bài
          </Link>
        </details>
      </Card>

      {a.status === 'DRAFT' && (
        <Alert tone="warning" title="Em chưa xác nhận đề bài">
          <Link to={`/assignments/${a.id}/confirm`} className="font-semibold underline">
            Kiểm tra và xác nhận đề
          </Link>{' '}
          trước khi tạo lộ trình nhé.
        </Alert>
      )}

      {roadmap ? (
        <Card>
          <h2 className="text-lg font-semibold">Mục tiêu</h2>
          <p className="mt-1 text-gray-700">{roadmap.learningGoal}</p>
          <ProgressBar
            done={roadmap.steps.filter((s) => s.status === 'COMPLETED_BY_STUDENT').length}
            total={roadmap.steps.length}
          />
          <p className="mt-2 text-xs text-gray-600">
            “Em đã hoàn thành” là do em tự đánh dấu, không phải AI chấm đúng/sai.
          </p>
          {next ? (
            <Link
              to={`/assignments/${a.id}/steps/${next.id}`}
              state={{ focusHeading: true }}
              className={buttonVariants({ variant: 'ghost', className: 'mt-3 w-full text-left sm:w-auto' })}
            >
              Đến bước {next.order}: {next.title}
            </Link>
          ) : (
            roadmap.steps.length > 0 && (
              <div className="mt-4">
                <h2 className="text-lg font-semibold">Nhìn lại bài làm</h2>
                {hinted.length > 0 && (
                  <p className="mt-1 text-sm text-gray-700">
                    Em đã nhận {hinted.reduce((sum, s) => sum + s.hintsRequested, 0)} gợi ý:{' '}
                    {hinted.map((s) => `Bước ${s.order} (${s.hintsRequested} gợi ý)`).join(', ')}.
                  </p>
                )}
                <p className="mt-1 text-sm text-gray-700">
                  Em đọc lại cả bài một lượt, so với mục tiêu ở trên và câu “Tự kiểm tra” ở từng bước nhé. Muốn sửa bước nào, em cứ mở lại bước đó.
                </p>
              </div>
            )
          )}
          <h2 className="mt-6 text-lg font-semibold">Các bước em sẽ làm</h2>
          <ol className="mt-3 flex flex-col gap-3">
            {roadmap.steps.map((s, index) => (
              <li key={s.id} className="relative">
                {index < roadmap.steps.length - 1 && (
                  <span aria-hidden className="absolute -bottom-3 left-[1.6rem] top-12 w-0.5 bg-accent-900/10" />
                )}
                <Reveal index={index}>
                <Link
                  to={`/assignments/${a.id}/steps/${s.id}`}
                  className="flex items-start gap-3 rounded-xl border border-hairline bg-surface p-3 transition duration-300 ease-apple hover:-translate-y-0.5"
                >
                  <span
                    aria-hidden
                    className={`mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-full text-sm font-semibold ${
                      s.status === 'COMPLETED_BY_STUDENT' ? 'bg-emerald-600 text-white' : 'bg-gray-100 text-gray-700'
                    }`}
                  >
                    {s.status === 'COMPLETED_BY_STUDENT' ? <Check className="h-4 w-4" strokeWidth={2.5} /> : s.order}
                  </span>
                  <span className="flex-1">
                    <span className="block font-medium text-gray-900">{s.title}</span>
                    <span className="block text-sm text-gray-600">{s.objective}</span>
                  </span>
                  <StepStatusBadge status={s.status} />
                </Link>
                </Reveal>
              </li>
            ))}
          </ol>
        </Card>
      ) : (
        a.status !== 'DRAFT' && (
          <EmptyState
            title="Chưa có lộ trình cho bài này"
            action={
              <Button loading={createRoadmap.isPending} onClick={() => createRoadmap.mutate()}>
                Tạo lộ trình học
              </Button>
            }
          >
            AI sẽ chia bài thành các bước nhỏ để em tự làm — không viết hộ, không đưa đáp án.
          </EmptyState>
        )
      )}
      {createRoadmap.isError && (
        <Alert
          tone={createRoadmap.error instanceof ApiError && createRoadmap.error.code === 'ROADMAP_NEEDS_CLARIFICATION' ? 'warning' : 'error'}
          title={createRoadmap.error instanceof ApiError && createRoadmap.error.code === 'ROADMAP_NEEDS_CLARIFICATION' ? 'Cần làm rõ đề bài' : 'Chưa tạo được lộ trình'}
        >
          <div className="flex flex-col items-start gap-3">
            <p>{errorMessage(createRoadmap.error)}</p>
            {createRoadmap.error instanceof ApiError && createRoadmap.error.code === 'ROADMAP_NEEDS_CLARIFICATION' && (
              <Link to={`/assignments/${a.id}/confirm`} className="font-semibold underline">Bổ sung hoặc sửa đề bài</Link>
            )}
            {createRoadmap.error instanceof ApiError && createRoadmap.error.code !== 'ROADMAP_NEEDS_CLARIFICATION' && (
              <Button variant="secondary" onClick={() => createRoadmap.mutate()}>Thử tạo lại</Button>
            )}
          </div>
        </Alert>
      )}

      <Card className="border-rose-200">
        {confirmDelete ? (
          <div className="flex flex-col gap-3">
            <p className="text-sm text-gray-800">
              Xoá bài này sẽ xoá cả lộ trình, tiến độ và tin nhắn liên quan. Không thể khôi phục.
            </p>
            {deleteAssignment.isError && <Alert tone="error">{errorMessage(deleteAssignment.error)}</Alert>}
            <div className="flex flex-wrap gap-2">
              <Button
                variant="danger"
                loading={deleteAssignment.isPending}
                onClick={() => deleteAssignment.mutate(a.id, { onSuccess: () => navigate('/', { replace: true }) })}
              >
                Xoá vĩnh viễn
              </Button>
              <Button variant="secondary" onClick={() => setConfirmDelete(false)}>
                Không xoá
              </Button>
            </div>
          </div>
        ) : (
          <Button variant="ghost" className="text-rose-700" onClick={() => setConfirmDelete(true)}>
            Xoá bài tập này
          </Button>
        )}
      </Card>
    </div>
  );
}
