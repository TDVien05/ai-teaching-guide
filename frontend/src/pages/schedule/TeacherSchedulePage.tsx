import { Fragment } from 'react';
import { Link,useSearchParams } from 'react-router';
import { QueryError } from '../../components/common/QueryError';
import { ScheduleForm } from '../../components/schedule/ScheduleForm';
import { WeekTimetable } from '../../components/schedule/WeekTimetable';
import { Alert, Button, Card, EmptyState, LoadingBlock, PageHeader, SelectField } from '../../components/ui';
import { useTeacherClasses } from '../../features/classes/api';
import { useConnectGoogle, useGoogleStatus, useSyncSchedule, useUnlinkGoogle } from '../../features/schedule/api';
import { errorMessage } from '../../lib/api/client';

const PAGE = 'mx-auto flex max-w-6xl flex-col gap-6 px-4 py-6 sm:px-6 lg:px-8 lg:py-8';

function GoogleCard({ result }: { result: string | null }) {
  const status = useGoogleStatus();
  const connect = useConnectGoogle();
  const unlink = useUnlinkGoogle();
  const sync = useSyncSchedule();
  const google = status.data;

  return (
    <Card>
      <h2 className="text-[17px] font-semibold tracking-tight text-gray-900">Google Calendar</h2>
      {result === 'connected' && <Alert tone="success" className="mt-3">Đã liên kết tài khoản Google.</Alert>}
      {result === 'error' && <Alert tone="error" className="mt-3">Chưa liên kết được với Google. Thầy/cô thử lại nhé.</Alert>}
      {status.isPending && <LoadingBlock />}
      {status.isError && <QueryError error={status.error} onRetry={() => status.refetch()} />}
      {google && !google.configured && (
        <p className="mt-2 text-sm text-gray-600">Liên kết Google Calendar chưa được cấu hình trên hệ thống. Lịch học vẫn dùng được bình thường.</p>
      )}
      {google?.configured && !google.linked && (
        <div className="mt-2 flex flex-col items-start gap-3">
          <p className="text-sm text-gray-600">Liên kết để mỗi buổi học trở thành một sự kiện lặp hằng tuần trong lịch Google của thầy/cô. Hệ thống chỉ được tạo và sửa sự kiện, không đọc thư hay danh bạ.</p>
          <Button onClick={() => connect.mutate()} loading={connect.isPending}>Liên kết Google Calendar</Button>
        </div>
      )}
      {google?.linked && (
        <div className="mt-2 flex flex-col items-start gap-3">
          <p className="text-sm text-gray-600">Đã liên kết. Buổi học thêm mới sẽ tự được tạo trong lịch Google. Hủy liên kết không xóa các sự kiện đã tạo.</p>
          <div className="flex flex-wrap gap-2">
            <Button variant="secondary" loading={sync.isPending} onClick={() => sync.mutate()}>Đồng bộ lại</Button>
            <Button variant="danger" loading={unlink.isPending} onClick={() => unlink.mutate()}>Hủy liên kết</Button>
          </div>
          {sync.isSuccess && (
            <p role="status" className="text-sm text-gray-600">
              {sync.data.failed === 0 ? 'Đã đồng bộ tất cả buổi học.' : `Còn ${sync.data.failed} buổi chưa đồng bộ được. Thầy/cô thử lại sau.`}
            </p>
          )}
        </div>
      )}
      {(connect.isError || unlink.isError || sync.isError) && (
        <Alert tone="error" className="mt-3">{errorMessage(connect.error ?? unlink.error ?? sync.error)}</Alert>
      )}
    </Card>
  );
}

/** Lịch dạy: the weekly sessions of each class, optionally mirrored into the teacher's Google Calendar. */
export function TeacherSchedulePage() {
  const classes = useTeacherClasses();
  const status = useGoogleStatus();
  const [params, setParams] = useSearchParams();
  const list = classes.data ?? [];
  const requested = params.get('class') ?? '';
  const classId = list.some((classroom) => classroom.id === requested) ? requested : (list[0]?.id ?? '');

  return (
    <div className={PAGE}>
      <PageHeader
        title="Lịch dạy"
        description="Đặt lịch học hằng tuần của từng lớp và, nếu muốn, đưa vào Google Calendar của thầy/cô."
        action={list.length > 0 ? (
          <div className="w-full sm:w-64">
            <SelectField label="Lớp" value={classId} onChange={(e) => setParams({ class: e.target.value })}>
              {list.map((classroom) => <option key={classroom.id} value={classroom.id}>{classroom.name}</option>)}
            </SelectField>
          </div>
        ) : undefined}
      />
      <GoogleCard result={params.get('google')} />
      {classes.isPending && <LoadingBlock />}
      {classes.isError && <QueryError error={classes.error} onRetry={() => classes.refetch()} />}
      {classes.data?.length === 0 && (
        <EmptyState title="Chưa có lớp nào" action={<Link to="/teacher/classes" className="text-sm font-medium text-accent-800 hover:underline">Đến trang Lớp học</Link>}>
          Hãy tạo lớp trước khi đặt lịch.
        </EmptyState>
      )}
      {list.length > 0 && (
        <Fragment key={classId}>
          <ScheduleForm classId={classId} />
          <WeekTimetable classId={classId} linked={Boolean(status.data?.linked)} />
        </Fragment>
      )}
    </div>
  );
}
