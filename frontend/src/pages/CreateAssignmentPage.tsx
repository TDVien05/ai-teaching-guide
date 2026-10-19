import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { Alert, Button, Card, PageHeader, SelectField, TextArea, TextField } from '../components/ui';
import { useCreateAssignment } from '../features/assignments/api';
import { useMe } from '../features/auth/api';
import { ApiError, errorMessage } from '../lib/api/client';
import type { Grade } from '../lib/api/types';
import { GRADES, MAX_PROMPT_CHARS, SUBJECTS, UNKNOWN_SUBJECT } from '../lib/constants';
import { newIdempotencyKey } from '../lib/format';

export function CreateAssignmentPage() {
  const me = useMe();
  const navigate = useNavigate();
  // Một key cho mỗi lần mở form: bấm gửi hai lần không tạo hai bài.
  const [idempotencyKey] = useState(newIdempotencyKey);
  const create = useCreateAssignment(idempotencyKey);
  const [grade, setGrade] = useState<Grade>(me.data?.grade ?? 6);
  const [subject, setSubject] = useState('');
  const [title, setTitle] = useState('');
  const [promptText, setPromptText] = useState('');
  const fieldErrors = create.error instanceof ApiError ? create.error.fieldErrors ?? {} : {};

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    create.mutate(
      { grade, subject: subject || undefined, title: title || undefined, inputType: 'TEXT', promptText },
      { onSuccess: (detail) => navigate(`/assignments/${detail.id}/confirm`) },
    );
  }

  return (
    <div className="mx-auto max-w-2xl">
      <PageHeader title="Thêm bài tập" description="Nhập đề bài, sau đó em kiểm tra lại trước khi nhờ AI lập lộ trình." />
      <Card>
        <form onSubmit={onSubmit} className="flex flex-col gap-4" noValidate>
          <div className="grid gap-4 sm:grid-cols-2">
            <SelectField label="Lớp" value={grade} onChange={(e) => setGrade(Number(e.target.value) as Grade)}>
              {GRADES.map((g) => (
                <option key={g} value={g}>
                  Lớp {g}
                </option>
              ))}
            </SelectField>
            <SelectField
              label="Môn học"
              value={subject}
              onChange={(e) => setSubject(e.target.value)}
              hint="Nếu chưa chắc, em chọn “Chưa rõ”."
            >
              <option value="">{UNKNOWN_SUBJECT}</option>
              {SUBJECTS.map((s) => (
                <option key={s} value={s}>
                  {s}
                </option>
              ))}
            </SelectField>
          </div>
          <TextField
            label="Tiêu đề (không bắt buộc)"
            placeholder="Ví dụ: Bài tập về tỉ lệ"
            value={title}
            maxLength={120}
            onChange={(e) => setTitle(e.target.value)}
            error={fieldErrors.title}
          />

          <fieldset className="flex flex-col gap-2">
            <legend className="text-sm font-medium text-slate-800">Cách nhập đề</legend>
            <label className="flex items-center gap-2 text-sm">
              <input type="radio" name="inputType" defaultChecked /> Gõ đề bài
            </label>
            <label className="flex items-center gap-2 text-sm text-slate-500">
              <input type="radio" name="inputType" disabled /> Tải ảnh hoặc PDF (sắp có)
            </label>
          </fieldset>

          <TextArea
            label="Đề bài"
            hint={`${promptText.length}/${MAX_PROMPT_CHARS} ký tự. Chép đúng đề, không cần ghi tên hay trường của em.`}
            value={promptText}
            maxLength={MAX_PROMPT_CHARS}
            onChange={(e) => setPromptText(e.target.value)}
            error={fieldErrors.promptText}
            required
          />

          {create.isError && <Alert tone="error">{errorMessage(create.error)}</Alert>}
          <div className="flex flex-wrap gap-2">
            <Button type="submit" loading={create.isPending} disabled={!promptText.trim()}>
              Tiếp tục
            </Button>
            <Button type="button" variant="secondary" onClick={() => navigate(-1)}>
              Huỷ
            </Button>
          </div>
        </form>
      </Card>
    </div>
  );
}
