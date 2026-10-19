import { useEffect, useState, type FormEvent } from 'react';
import { useNavigate, useParams } from 'react-router';
import { QueryError } from '../components/QueryError';
import { Alert, Button, Card, LoadingBlock, PageHeader, SelectField, TextArea } from '../components/ui';
import { useAssignment, useConfirmPrompt, useExtraction } from '../features/assignments/api';
import { errorMessage } from '../lib/api/client';
import type { Grade } from '../lib/api/types';
import { GRADES, MAX_PROMPT_CHARS, SUBJECTS, UNKNOWN_SUBJECT } from '../lib/constants';

/** Màn hình "xác nhận đề bài đã nhận diện" (PROJECT.md §4.1 bước 4). Chỉ đề đã xác nhận mới được gửi tới AI. */
export function ConfirmPromptPage() {
  const { id = '' } = useParams();
  const navigate = useNavigate();
  const assignment = useAssignment(id);
  const extraction = useExtraction(id);
  const confirm = useConfirmPrompt(id);

  const [text, setText] = useState('');
  const [subject, setSubject] = useState('');
  const [grade, setGrade] = useState<Grade>(6);
  const [initialised, setInitialised] = useState(false);

  useEffect(() => {
    if (!initialised && assignment.data && extraction.data) {
      setText(assignment.data.confirmedPromptText ?? extraction.data.text ?? '');
      setSubject(assignment.data.subject ?? '');
      setGrade(assignment.data.grade);
      setInitialised(true);
    }
  }, [initialised, assignment.data, extraction.data]);

  if (assignment.isPending || extraction.isPending) return <LoadingBlock />;
  if (assignment.isError) return <QueryError error={assignment.error} onRetry={() => assignment.refetch()} />;
  if (extraction.isError) return <QueryError error={extraction.error} onRetry={() => extraction.refetch()} />;

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    confirm.mutate(
      { promptText: text, subject: subject || UNKNOWN_SUBJECT, grade },
      { onSuccess: () => navigate(`/assignments/${id}`) },
    );
  }

  return (
    <div className="mx-auto max-w-2xl">
      <PageHeader title="Kiểm tra lại đề bài" description={assignment.data.title} />
      <Card>
        <form onSubmit={onSubmit} className="flex flex-col gap-4" noValidate>
          <Alert tone="info">
            Em đọc kỹ và sửa nếu đề bị sai, thiếu chữ hoặc thiếu số liệu. AI chỉ dùng đúng nội dung em xác nhận ở đây.
          </Alert>
          {extraction.data.warnings.map((w) => (
            <Alert key={w} tone="warning">
              {w}
            </Alert>
          ))}
          <TextArea
            label="Nội dung đề bài"
            value={text}
            maxLength={MAX_PROMPT_CHARS}
            hint={`${text.length}/${MAX_PROMPT_CHARS} ký tự`}
            onChange={(e) => setText(e.target.value)}
            required
          />
          <div className="grid gap-4 sm:grid-cols-2">
            <SelectField label="Lớp" value={grade} onChange={(e) => setGrade(Number(e.target.value) as Grade)}>
              {GRADES.map((g) => (
                <option key={g} value={g}>
                  Lớp {g}
                </option>
              ))}
            </SelectField>
            <SelectField label="Môn học" value={subject} onChange={(e) => setSubject(e.target.value)}>
              <option value="">{UNKNOWN_SUBJECT}</option>
              {SUBJECTS.map((s) => (
                <option key={s} value={s}>
                  {s}
                </option>
              ))}
            </SelectField>
          </div>
          {confirm.isError && <Alert tone="error">{errorMessage(confirm.error)}</Alert>}
          <div className="flex flex-wrap gap-2">
            <Button type="submit" loading={confirm.isPending} disabled={!text.trim()}>
              Em đã kiểm tra, xác nhận đề
            </Button>
            <Button type="button" variant="secondary" onClick={() => navigate('/')}>
              Để sau
            </Button>
          </div>
        </form>
      </Card>
    </div>
  );
}
