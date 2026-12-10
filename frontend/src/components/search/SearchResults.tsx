import { Link } from 'react-router';
import { useSearch } from '../../features/search/api';
import { SUBJECT } from '../../lib/constants';
import { QueryError } from '../common/QueryError';
import { Badge, EmptyState, LoadingBlock } from '../ui';

export function SearchResults({ query }: { query: string }) {
  const search = useSearch(query);
  if (query.trim().length < 2) {
    return <p className="text-sm text-gray-600">Em nhập ít nhất 2 ký tự để tìm.</p>;
  }
  if (search.isPending) return <LoadingBlock label="Đang tìm..." />;
  if (search.isError) return <QueryError error={search.error} onRetry={() => search.refetch()} />;
  const { hits, mode } = search.data;
  if (hits.length === 0) {
    return <EmptyState title="Không tìm thấy bài nào">Em thử từ khoá khác, ví dụ tên chủ đề hoặc một cụm từ trong đề.</EmptyState>;
  }
  return (
    <div className="flex flex-col gap-3">
      <p className="text-xs text-gray-600" aria-live="polite">
        {hits.length} kết quả · {mode === 'HYBRID' ? 'tìm theo từ khoá và theo nghĩa' : 'tìm theo từ khoá'}
      </p>
      <ul className="flex flex-col gap-3">
        {hits.map((h) => (
          <li key={h.assignmentId}>
            <Link
              to={h.status === 'DRAFT' ? `/assignments/${h.assignmentId}/confirm` : `/assignments/${h.assignmentId}`}
              className="block rounded-2xl bg-surface p-4 shadow-apple transition duration-200 ease-apple hover:-translate-y-0.5 hover:shadow-apple-lg"
            >
              <div className="flex flex-wrap items-start justify-between gap-2">
                <h2 className="font-semibold text-gray-900">{h.title}</h2>
                <span className="flex gap-1">
                  {h.contentType === 'FIGURE' && <Badge tone="amber">Mô tả hình</Badge>}
                  {h.source === 'ATTACHMENT' && (
                    <Badge tone="slate">{h.pageNumber ? `Tệp · trang ${h.pageNumber}` : 'Tệp'}</Badge>
                  )}
                </span>
              </div>
              <p className="mt-1 text-xs text-gray-600">
                {h.subject ?? SUBJECT} · Lớp {h.grade}
              </p>
              <p className="mt-2 text-sm text-gray-700">{h.snippet}</p>
            </Link>
          </li>
        ))}
      </ul>
    </div>
  );
}
