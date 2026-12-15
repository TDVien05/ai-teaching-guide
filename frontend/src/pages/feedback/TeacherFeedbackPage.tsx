import { useState, type FormEvent } from 'react';
import { Alert, Button, Card, PageHeader, SelectField, TextArea } from '../../components/ui';
import { useSendSystemFeedback } from '../../features/feedback/api';
import { errorMessage } from '../../lib/api/client';
import type { StaffFeedback } from '../../lib/api/types';

export const FEEDBACK_CATEGORY_LABELS: Record<StaffFeedback['category'], string> = {
  BUG: 'Lỗi hệ thống',
  OTHER: 'Góp ý khác',
};

/** Teacher workspace: send feedback about the system to the admins. */
export function TeacherFeedbackPage() {
  const send = useSendSystemFeedback();
  const [category, setCategory] = useState<StaffFeedback['category']>('BUG');
  const [comment, setComment] = useState('');

  function onSubmit(event: FormEvent) {
    event.preventDefault();
    send.mutate({ category, comment: comment.trim() }, { onSuccess: () => setComment('') });
  }

  return (
    <div className="mx-auto flex max-w-2xl flex-col gap-6 px-4 py-6 sm:px-6 lg:px-8 lg:py-8">
      <PageHeader title="Góp ý hệ thống" description="Báo lỗi hoặc gửi ý kiến để nhóm phát triển cải thiện hệ thống." />
      <Card>
        <form onSubmit={onSubmit} className="flex flex-col gap-4" noValidate>
          <SelectField label="Loại góp ý" value={category} onChange={(e) => setCategory(e.target.value as StaffFeedback['category'])}>
            {Object.entries(FEEDBACK_CATEGORY_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </SelectField>
          <TextArea
            label="Nội dung"
            rows={6}
            maxLength={1000}
            value={comment}
            hint="Tối đa 1000 ký tự. Vui lòng không ghi tên học sinh hay thông tin cá nhân."
            onChange={(e) => setComment(e.target.value)}
          />
          {send.isError && <Alert tone="error">{errorMessage(send.error)}</Alert>}
          {send.isSuccess && <Alert tone="success">{send.data.message}</Alert>}
          <div>
            <Button type="submit" loading={send.isPending} disabled={!comment.trim()}>Gửi góp ý</Button>
          </div>
        </form>
      </Card>
    </div>
  );
}
