import { Repeat } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { useAddSession } from '../../features/schedule/api';
import { errorMessage } from '../../lib/api/client';
import { cn } from '../../lib/utils';
import { Alert, Button, Card, TextField } from '../ui';
import { occursBetween, weekdayOf, WEEKDAYS } from './weekdays';

/**
 * Adds sessions to a class. By default one session on one date. "Lặp lại hằng tuần" turns it into a weekly series from
 * a start date to the end of the term, on any number of weekdays that share the same time and room; each weekday is one
 * schedule row.
 */
export function ScheduleForm({ classId }: { classId: string }) {
  const add = useAddSession(classId);
  const [repeat, setRepeat] = useState(false);
  const [date, setDate] = useState('');
  const [until, setUntil] = useState('');
  const [days, setDays] = useState<number[]>([]);
  const [startTime, setStartTime] = useState('07:30');
  const [endTime, setEndTime] = useState('09:00');
  const [room, setRoom] = useState('');
  const [note, setNote] = useState('');
  const [problem, setProblem] = useState('');
  const [added, setAdded] = useState(0);

  function pickDate(value: string) {
    setDate(value);
    // The weekday of the start date is the natural first choice, so the teacher only adds the others.
    if (repeat && value && days.length === 0) setDays([weekdayOf(value)]);
  }

  function toggleRepeat() {
    const next = !repeat;
    setRepeat(next);
    if (next && date && days.length === 0) setDays([weekdayOf(date)]);
  }

  function toggleDay(value: number) {
    setDays((current) => (current.includes(value) ? current.filter((day) => day !== value) : [...current, value].sort()));
  }

  function check(): string {
    if (endTime <= startTime) return 'Giờ kết thúc phải sau giờ bắt đầu.';
    if (!repeat) return '';
    if (days.length === 0) return 'Thầy/cô hãy chọn ít nhất một thứ trong tuần.';
    if (until < date) return 'Ngày kết thúc phải sau hoặc trùng ngày bắt đầu.';
    const missing = days.find((day) => !occursBetween(day, date, until));
    if (missing) return `Khoảng ngày này không có buổi nào vào ${WEEKDAYS[missing - 1].name.toLowerCase()}.`;
    return '';
  }

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setAdded(0);
    const message = check();
    setProblem(message);
    if (message) return;
    // One date is a series of one: the same date at both ends.
    const series = repeat ? days.map((weekday) => ({ weekday, startsOn: date, endsOn: until })) : [{ weekday: weekdayOf(date), startsOn: date, endsOn: date }];
    try {
      for (const item of series) await add.mutateAsync({ ...item, startTime, endTime, room, note });
      setAdded(series.length);
      setRoom('');
      setNote('');
    } catch {
      // The error shows through add.error.
    }
  }

  const ready = repeat ? Boolean(date && until && days.length > 0) : Boolean(date);

  return (
    <Card>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="text-[17px] font-semibold tracking-tight text-gray-900">Thêm buổi học</h2>
        <Button type="button" variant="secondary" size="sm" aria-pressed={repeat} onClick={toggleRepeat} className={cn(repeat && 'border-accent-700 bg-active')}>
          <Repeat aria-hidden className="h-4 w-4" /> Lặp lại hằng tuần
        </Button>
      </div>

      <form onSubmit={onSubmit} className="mt-4 flex flex-col gap-5" noValidate>
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {repeat ? (
            <>
              <TextField label="Bắt đầu từ ngày" type="date" value={date} onChange={(e) => pickDate(e.target.value)} />
              <TextField label="Lặp đến ngày" type="date" value={until} onChange={(e) => setUntil(e.target.value)} hint="Ngày cuối của học kỳ." />
            </>
          ) : (
            <TextField label="Ngày học" type="date" value={date} onChange={(e) => pickDate(e.target.value)} />
          )}
          <TextField label="Bắt đầu" type="time" value={startTime} onChange={(e) => setStartTime(e.target.value)} />
          <TextField label="Kết thúc" type="time" value={endTime} onChange={(e) => setEndTime(e.target.value)} />
        </div>

        {repeat && (
          <fieldset>
            <legend className="mb-1.5 text-sm font-medium text-gray-900">Lặp vào các thứ</legend>
            <div className="flex flex-wrap gap-2">
              {WEEKDAYS.map(({ value, short, name }) => (
                <button
                  key={value}
                  type="button"
                  aria-pressed={days.includes(value)}
                  aria-label={name}
                  onClick={() => toggleDay(value)}
                  className={cn(
                    'h-11 w-12 rounded-lg border text-sm transition-colors sm:h-9 sm:w-11',
                    days.includes(value) ? 'border-accent-700 bg-active font-semibold text-accent-800' : 'border-gray-300 bg-surface text-gray-600 hover:bg-hover',
                  )}
                >
                  {short}
                </button>
              ))}
            </div>
            <p className="mt-1.5 text-xs text-gray-500">Các thứ đã chọn dùng chung giờ học và phòng bên dưới.</p>
          </fieldset>
        )}

        <div className="grid gap-4 sm:grid-cols-2">
          <TextField label="Phòng học hoặc đường dẫn" maxLength={100} value={room} onChange={(e) => setRoom(e.target.value)} />
          <TextField label="Ghi chú" maxLength={500} value={note} onChange={(e) => setNote(e.target.value)} />
        </div>

        {(problem || add.isError) && <Alert tone="error">{problem || errorMessage(add.error)}</Alert>}
        {added > 0 && !problem && <p role="status" className="text-sm text-gray-600">Đã thêm {added} buổi học.</p>}
        <div>
          <Button type="submit" loading={add.isPending} disabled={!ready}>{repeat && days.length > 1 ? `Thêm ${days.length} buổi học` : 'Thêm buổi học'}</Button>
        </div>
      </form>
    </Card>
  );
}
