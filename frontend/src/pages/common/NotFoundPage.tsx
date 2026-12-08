import { Link } from 'react-router';
import { EmptyState } from '../../components/ui';

export function NotFoundPage() {
  return (
    <EmptyState
      title="Không tìm thấy trang này"
      action={
        <Link to="/" className="font-semibold text-accent-800 underline">
          Về trang bài tập
        </Link>
      }
    >
      Đường dẫn có thể đã thay đổi hoặc bài tập đã bị xoá.
    </EmptyState>
  );
}
