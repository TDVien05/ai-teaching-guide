import { QueryError } from '../../components/common/QueryError';
import { Card, EmptyState, LoadingBlock, PageHeader } from '../../components/ui';
import { useTeacherFeedback } from '../../features/feedback/api';
import { formatDateTime } from '../../lib/format';
import { FEEDBACK_CATEGORY_LABELS } from './TeacherFeedbackPage';

/** Admin workspace: what teachers reported. The sender is only a role, never a name. */
export function AdminFeedbackPage() {
  const feedback = useTeacherFeedback();

  return (
    <div className="mx-auto flex max-w-3xl flex-col gap-6 px-4 py-6 sm:px-6 lg:px-8 lg:py-8">
      <PageHeader title="Phản hồi" description="Góp ý về hệ thống do giảng viên gửi, mới nhất ở trên." />
      {feedback.isPending && <LoadingBlock />}
      {feedback.isError && <QueryError error={feedback.error} onRetry={() => feedback.refetch()} />}
      {feedback.data?.length === 0 && <EmptyState title="Chưa có góp ý nào" />}
      {feedback.data && feedback.data.length > 0 && (
        <ul className="flex flex-col gap-3">
          {feedback.data.map((item, index) => (
            // Reports carry no id on purpose, so the position is part of the key.
            <li key={`${index}-${item.createdAt}`}>
              <Card>
                <p className="text-sm text-gray-500">
                  <span className="font-semibold text-gray-900">{FEEDBACK_CATEGORY_LABELS[item.category]}</span> · Giảng viên · {formatDateTime(item.createdAt)}
                </p>
                <p className="mt-2 whitespace-pre-wrap break-words text-sm leading-6 text-gray-800">{item.comment}</p>
              </Card>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
