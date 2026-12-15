import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { Alert, Button, Card, PageHeader, SelectField, TextArea, TextField } from '../../components/ui';
import { useCreateAssignment } from '../../features/assignments/api';
import { useMe } from '../../features/auth/api';
import { ApiError, api, errorMessage } from '../../lib/api/client';
import type { Attachment, Grade } from '../../lib/api/types';
import { ACCEPTED_FILE_TYPES, GRADES, MAX_FILES, MAX_FILE_MB, MAX_PROMPT_CHARS, SUBJECT } from '../../lib/constants';
import { newIdempotencyKey } from '../../lib/format';

type Mode = 'TEXT' | 'FILE';

export function CreateAssignmentPage() {
  const me = useMe();
  const navigate = useNavigate();
  // One key per form opening: submitting twice does not create two assignments.
  const [idempotencyKey] = useState(newIdempotencyKey);
  const create = useCreateAssignment(idempotencyKey);
  const [mode, setMode] = useState<Mode>('TEXT');
  const [grade, setGrade] = useState<Grade>(me.data?.grade ?? 6);
  const [title, setTitle] = useState('');
  const [promptText, setPromptText] = useState('');
  const [files, setFiles] = useState<File[]>([]);
  const [fileError, setFileError] = useState<string>();
  const [uploading, setUploading] = useState(false);
  const fieldErrors = create.error instanceof ApiError ? create.error.fieldErrors ?? {} : {};

  function pickFiles(list: FileList | null) {
    const picked = Array.from(list ?? []);
    setFileError(undefined);
    if (picked.length > MAX_FILES) {
      setFileError(`Em chỉ chọn được tối đa ${MAX_FILES} tệp.`);
      return;
    }
    const tooBig = picked.find((f) => f.size > MAX_FILE_MB * 1024 * 1024);
    if (tooBig) {
      setFileError(`Tệp "${tooBig.name}" lớn hơn ${MAX_FILE_MB} MB.`);
      return;
    }
    setFiles(picked);
  }

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    const inputType = mode === 'TEXT' ? 'TEXT' : files.some((f) => f.type === 'application/pdf') ? 'PDF' : 'IMAGE';
    create.mutate(
      {
        grade,
        title: title || undefined,
        inputType,
        promptText: mode === 'TEXT' ? promptText : '',
      },
      {
        onSuccess: async (detail) => {
          if (mode === 'FILE') {
            setUploading(true);
            const errors: string[] = [];
            for (const file of files) {
              const form = new FormData();
              form.append('file', file);
              try {
                await api<Attachment>(`/assignments/${detail.id}/attachments`, { method: 'POST', body: form });
              } catch (err) {
                errors.push(`${file.name}: ${errorMessage(err)}`);
              }
            }
            setUploading(false);
            navigate(`/assignments/${detail.id}/confirm`, { state: { uploadErrors: errors } });
            return;
          }
          navigate(`/assignments/${detail.id}/confirm`);
        },
      },
    );
  }

  const canSubmit = mode === 'TEXT' ? promptText.trim().length > 0 : files.length > 0;

  return (
    <div className="mx-auto max-w-2xl">
      <PageHeader title="Thêm bài tập" description="Nhập hoặc tải đề Ngữ văn, sau đó em kiểm tra lại trước khi nhờ AI lập lộ trình." />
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
            <div className="flex flex-col justify-end gap-1">
              <span className="text-sm font-medium text-gray-800">Môn học</span>
              <p className="flex min-h-11 items-center text-sm font-semibold text-accent-800">{SUBJECT}</p>
            </div>
          </div>
          <TextField
            label="Tiêu đề (không bắt buộc)"
            placeholder="Ví dụ: Cảm nhận bài ca dao về tình mẹ"
            value={title}
            maxLength={120}
            onChange={(e) => setTitle(e.target.value)}
            error={fieldErrors.title}
          />

          <fieldset className="flex flex-col gap-2">
            <legend className="text-sm font-medium text-gray-800">Cách nhập đề</legend>
            <label className="flex items-center gap-2 text-sm">
              <input type="radio" name="inputType" checked={mode === 'TEXT'} onChange={() => setMode('TEXT')} /> Gõ đề bài
            </label>
            <label className="flex items-center gap-2 text-sm">
              <input type="radio" name="inputType" checked={mode === 'FILE'} onChange={() => setMode('FILE')} /> Tải ảnh
              hoặc PDF
            </label>
          </fieldset>

          {mode === 'TEXT' ? (
            <TextArea
              label="Đề bài"
              hint={`${promptText.length}/${MAX_PROMPT_CHARS} ký tự. Chép đúng đề và ngữ liệu, không cần ghi tên hay trường của em.`}
              value={promptText}
              maxLength={MAX_PROMPT_CHARS}
              onChange={(e) => setPromptText(e.target.value)}
              error={fieldErrors.promptText}
              required
            />
          ) : (
            <div className="flex flex-col gap-2">
              <label htmlFor="files" className="text-sm font-medium text-gray-800">
                Tệp đề bài
              </label>
              <input
                id="files"
                type="file"
                multiple
                accept={ACCEPTED_FILE_TYPES}
                onChange={(e) => pickFiles(e.target.files)}
                className="text-sm file:mr-3 file:rounded-lg file:border file:border-gray-300 file:bg-surface file:px-3 file:py-2 file:font-medium file:text-gray-900"
                aria-describedby="files-hint"
              />
              <p id="files-hint" className="text-xs text-gray-600">
                Ảnh JPG/PNG/WEBP hoặc PDF, tối đa {MAX_FILES} tệp, mỗi tệp ≤ {MAX_FILE_MB} MB. PDF scan và trang có hình vẽ
                sẽ được AI đọc và mô tả hình để em kiểm tra lại. Em nhớ che tên, lớp, trường trước khi chụp nhé.
              </p>
              {files.length > 0 && (
                <ul className="text-xs text-gray-700">
                  {files.map((f) => (
                    <li key={f.name}>• {f.name}</li>
                  ))}
                </ul>
              )}
              {fileError && <Alert tone="error">{fileError}</Alert>}
            </div>
          )}

          {create.isError && <Alert tone="error">{errorMessage(create.error)}</Alert>}
          <div className="flex flex-wrap gap-2">
            <Button type="submit" loading={create.isPending || uploading} disabled={!canSubmit}>
              {uploading ? 'Đang tải tệp...' : 'Tiếp tục'}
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
