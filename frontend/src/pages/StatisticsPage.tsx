import { QueryError } from '../components/QueryError';
import { Card, EmptyState, LoadingBlock, PageHeader } from '../components/ui';
import { useStatistics } from '../features/statistics/api';

function Tile({ label, value }: { label: string; value: number }) {
  return (
    <div className="rounded-2xl border border-teal-900/10 bg-gradient-to-br from-white to-teal-50/60 p-5 shadow-[0_10px_32px_-26px_rgba(15,78,76,0.5)]">
      <p className="text-3xl font-bold tracking-tight text-teal-800">{value}</p>
      <p className="mt-1 text-sm text-slate-600">{label}</p>
    </div>
  );
}

export function StatisticsPage() {
  const stats = useStatistics();

  return (
    <div>
      <PageHeader title="Thống kê học tập" description="Nhìn lại hành trình tự học của em." />
      {stats.isPending ? (
        <LoadingBlock />
      ) : stats.isError ? (
        <QueryError error={stats.error} onRetry={() => stats.refetch()} />
      ) : stats.data.totalAssignments === 0 ? (
        <EmptyState title="Chưa có số liệu">Khi em thêm bài tập và làm theo lộ trình, thống kê sẽ hiện ở đây.</EmptyState>
      ) : (
        <div className="flex flex-col gap-4">
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
            <Tile label="Bài tập đã thêm" value={stats.data.totalAssignments} />
            <Tile label="Bài có lộ trình" value={stats.data.assignmentsWithRoadmap} />
            <Tile label="Bước em tự hoàn thành" value={stats.data.stepsCompletedByStudent} />
            <Tile label="Tổng số bước" value={stats.data.totalSteps} />
            <Tile label="Lần xin gợi ý" value={stats.data.hintsRequested} />
            <Tile label="Ngày học (30 ngày qua)" value={stats.data.activeDaysLast30} />
          </div>
          <Card>
            <h2 className="text-lg font-semibold">Theo môn</h2>
            <ul className="mt-3 divide-y divide-slate-100">
              {stats.data.bySubject.map((s) => (
                <li key={s.subject} className="flex justify-between py-2 text-sm">
                  <span>{s.subject}</span>
                  <span className="font-semibold">{s.assignments} bài</span>
                </li>
              ))}
            </ul>
          </Card>
          <p className="text-xs text-slate-600">{stats.data.note}</p>
        </div>
      )}
    </div>
  );
}
