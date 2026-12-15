import { useDeleteSession, useSchedule } from '../../features/schedule/api';
import { errorMessage } from '../../lib/api/client';
import { formatDate } from '../../lib/format';
import { QueryError } from '../common/QueryError';
import { Alert, Button, EmptyState, LoadingBlock } from '../ui';
import { WEEKDAYS } from './weekdays';

const hhmm = (time: string) => time.slice(0, 5);

/** The class's week: one column per weekday on wide screens, only the days that have sessions on small ones. */
export function WeekTimetable({ classId, linked }: { classId: string; linked: boolean }) {
  const schedule = useSchedule(classId);
  const remove = useDeleteSession(classId);
  if (schedule.isPending) return <LoadingBlock />;
  if (schedule.isError) return <QueryError error={schedule.error} onRetry={() => schedule.refetch()} />;
  if (schedule.data.length === 0) return <EmptyState title="Lớp chưa có buổi học nào">Thêm buổi học ở biểu mẫu bên trên.</EmptyState>;

  return (
    <div className="flex flex-col gap-3">
      {remove.isError && <Alert tone="error">{errorMessage(remove.error)}</Alert>}
      <div className="grid gap-3 md:grid-cols-7">
        {WEEKDAYS.map(({ value, name }) => {
          const items = schedule.data.filter((item) => item.weekday === value);
          return (
            <section key={value} aria-label={name} className={items.length === 0 ? 'hidden md:block' : undefined}>
              <h3 className="mb-2 text-sm font-semibold text-gray-900">{name}</h3>
              <ul className="flex flex-col gap-2">
                {items.length === 0 && <li aria-hidden className="rounded-lg border border-dashed border-hairline px-3 py-4 text-center text-xs text-gray-400">Trống</li>}
                {items.map((item) => (
                  <li key={item.id} className="surface flex flex-col gap-1 p-3">
                    <p className="text-sm font-semibold text-gray-900">{hhmm(item.startTime)}–{hhmm(item.endTime)}</p>
                    {item.room && <p className="break-words text-sm text-gray-700">{item.room}</p>}
                    <p className="text-xs text-gray-500">
                      {item.startsOn === item.endsOn ? formatDate(item.startsOn) : `${formatDate(item.startsOn)} – ${formatDate(item.endsOn)}`}
                    </p>
                    {item.note && <p className="break-words text-xs text-gray-600">{item.note}</p>}
                    {linked && <p className="text-xs text-gray-500">{item.synced ? 'Đã có trong Google Calendar' : 'Chưa đồng bộ'}</p>}
                    <Button variant="danger" size="sm" className="mt-1 self-start" aria-label={`Xóa buổi ${name} ${hhmm(item.startTime)}`} disabled={remove.isPending} onClick={() => remove.mutate(item.id)}>
                      Xóa
                    </Button>
                  </li>
                ))}
              </ul>
            </section>
          );
        })}
      </div>
    </div>
  );
}
