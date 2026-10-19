import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { QueryError } from '../components/QueryError';
import { SearchResults } from '../components/SearchResults';
import { AssignmentStatusBadge } from '../components/StatusBadges';
import { Button, EmptyState, LoadingBlock, PageHeader, SelectField, TextField } from '../components/ui';
import { useAssignments } from '../features/assignments/api';
import { useMe } from '../features/auth/api';
import { SUBJECTS, UNKNOWN_SUBJECT } from '../lib/constants';
import { formatDate } from '../lib/format';

const linkButton =
  'inline-flex min-h-11 items-center justify-center rounded-lg bg-teal-700 px-4 py-2 text-sm font-semibold text-white hover:bg-teal-800';

export function DashboardPage() {
  const me = useMe();
  const [subject, setSubject] = useState('');
  const [page, setPage] = useState(0);
  const [searchInput, setSearchInput] = useState('');
  const [query, setQuery] = useState('');
  const assignments = useAssignments(subject || undefined, page);

  useEffect(() => {
    const t = setTimeout(() => setQuery(searchInput), 300);
    return () => clearTimeout(t);
  }, [searchInput]);

  return (
    <div>
      <PageHeader
        title="Bài tập của em"
        description={me.data ? `Chào ${me.data.displayName}! Hôm nay em muốn tự tìm hiểu bài nào?` : undefined}
        action={
          <Link to="/assignments/new" className={linkButton}>
            + Thêm bài tập
          </Link>
        }
      />

      <div className="mb-4">
        <TextField
          label="Tìm trong bài tập của em"
          type="search"
          placeholder="Ví dụ: diện tích tam giác, phương trình..."
          value={searchInput}
          onChange={(e) => setSearchInput(e.target.value)}
          hint="Tìm cả trong ảnh/PDF đã tải lên và phần mô tả hình. Gõ không dấu cũng được."
        />
      </div>

      {searchInput.trim() ? (
        <SearchResults query={query} />
      ) : (
      <>
      <div className="mb-4 max-w-xs">
        <SelectField
          label="Lọc theo môn"
          value={subject}
          onChange={(e) => {
            setSubject(e.target.value);
            setPage(0);
          }}
        >
          <option value="">Tất cả các môn</option>
          {SUBJECTS.map((s) => (
            <option key={s} value={s}>
              {s}
            </option>
          ))}
        </SelectField>
      </div>

      {assignments.isPending ? (
        <LoadingBlock />
      ) : assignments.isError ? (
        <QueryError error={assignments.error} onRetry={() => assignments.refetch()} />
      ) : assignments.data.items.length === 0 ? (
        <EmptyState
          title={subject ? `Chưa có bài môn ${subject}` : 'Em chưa có bài tập nào'}
          action={
            <Link to="/assignments/new" className={linkButton}>
              Thêm bài tập đầu tiên
            </Link>
          }
        >
          Hãy nhập một đề bài, mình sẽ cùng em chia nhỏ thành các bước để tự làm.
        </EmptyState>
      ) : (
        <>
          <ul className="flex flex-col gap-3">
            {assignments.data.items.map((a) => (
              <li key={a.id}>
                <Link
                  to={a.status === 'DRAFT' ? `/assignments/${a.id}/confirm` : `/assignments/${a.id}`}
                  className="block rounded-xl border border-slate-200 bg-white p-4 shadow-sm hover:border-teal-400"
                >
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <h2 className="font-semibold text-slate-900">{a.title}</h2>
                    <AssignmentStatusBadge status={a.status} />
                  </div>
                  <p className="mt-1 text-sm text-slate-600">
                    {a.subject ?? UNKNOWN_SUBJECT} · Lớp {a.grade} · Cập nhật {formatDate(a.updatedAt)}
                  </p>
                  {a.progress.totalSteps > 0 && (
                    <div className="mt-3">
                      <div
                        className="h-2 w-full overflow-hidden rounded-full bg-slate-100"
                        role="progressbar"
                        aria-valuemin={0}
                        aria-valuemax={a.progress.totalSteps}
                        aria-valuenow={a.progress.completedSteps}
                        aria-label="Số bước em đã tự hoàn thành"
                      >
                        <div
                          className="h-full bg-teal-600"
                          style={{ width: `${(a.progress.completedSteps / a.progress.totalSteps) * 100}%` }}
                        />
                      </div>
                      <p className="mt-1 text-xs text-slate-600">
                        Em đã hoàn thành {a.progress.completedSteps}/{a.progress.totalSteps} bước
                        {a.progress.hintsRequested > 0 && ` · ${a.progress.hintsRequested} lần xin gợi ý`}
                      </p>
                    </div>
                  )}
                </Link>
              </li>
            ))}
          </ul>
          {assignments.data.totalPages > 1 && (
            <nav aria-label="Phân trang" className="mt-4 flex items-center justify-between">
              <Button variant="secondary" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
                Trang trước
              </Button>
              <span className="text-sm text-slate-600">
                Trang {page + 1}/{assignments.data.totalPages}
              </span>
              <Button
                variant="secondary"
                disabled={page + 1 >= assignments.data.totalPages}
                onClick={() => setPage((p) => p + 1)}
              >
                Trang sau
              </Button>
            </nav>
          )}
        </>
      )}
      </>
      )}
    </div>
  );
}
