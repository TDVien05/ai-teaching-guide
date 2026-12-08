import { CalendarDays, CheckCircle2, FileText, Lightbulb, ListChecks, Map as MapIcon, type LucideIcon } from 'lucide-react';
import { CountUp } from '../../components/motion/CountUp';
import { Reveal } from '../../components/motion/Reveal';
import { QueryError } from '../../components/common/QueryError';
import { EmptyState, LoadingBlock, PageHeader } from '../../components/ui';
import { useStatistics } from '../../features/statistics/api';

function Tile({ label, value, icon: Icon, index }: { label: string; value: number; icon: LucideIcon; index: number }) {
  return (
    <Reveal index={index} className="h-full">
      <div className="surface h-full p-5">
        <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-accent-700/10 text-accent-700">
          <Icon aria-hidden className="h-5 w-5" />
        </span>
        <p className="mt-4 text-3xl font-semibold tracking-tight text-accent-800">
          <CountUp value={value} />
        </p>
        <p className="mt-1 text-sm text-gray-600">{label}</p>
      </div>
    </Reveal>
  );
}

export function StatisticsPage() {
  const stats = useStatistics();

  return (
    <div>
      <PageHeader title="Thống kê học tập" description="Nhìn lại hành trình tự học Ngữ văn của em." />
      {stats.isPending ? (
        <LoadingBlock />
      ) : stats.isError ? (
        <QueryError error={stats.error} onRetry={() => stats.refetch()} />
      ) : stats.data.totalAssignments === 0 ? (
        <EmptyState title="Chưa có số liệu">Khi em thêm bài tập và làm theo lộ trình, thống kê sẽ hiện ở đây.</EmptyState>
      ) : (
        <div className="flex flex-col gap-4">
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
            <Tile label="Bài tập đã thêm" value={stats.data.totalAssignments} icon={FileText} index={0} />
            <Tile label="Bài có lộ trình" value={stats.data.assignmentsWithRoadmap} icon={MapIcon} index={1} />
            <Tile label="Bước em tự hoàn thành" value={stats.data.stepsCompletedByStudent} icon={CheckCircle2} index={2} />
            <Tile label="Tổng số bước" value={stats.data.totalSteps} icon={ListChecks} index={3} />
            <Tile label="Lần xin gợi ý" value={stats.data.hintsRequested} icon={Lightbulb} index={4} />
            <Tile label="Ngày học (30 ngày qua)" value={stats.data.activeDaysLast30} icon={CalendarDays} index={5} />
          </div>
          <p className="text-xs text-gray-600">{stats.data.note}</p>
        </div>
      )}
    </div>
  );
}
