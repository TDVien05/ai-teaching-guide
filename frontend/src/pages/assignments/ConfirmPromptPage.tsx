import { useEffect, useState, type FormEvent } from 'react';
import { useLocation, useNavigate, useParams } from 'react-router';
import { AttachmentList } from '../../components/assignments/AttachmentList';
import { QueryError } from '../../components/common/QueryError';
import { Alert, Button, Card, LoadingBlock, PageHeader, SelectField, Spinner, TextArea } from '../../components/ui';
import {
  useAssignment,
  useConfirmPrompt,
  useDeleteAttachment,
  useExtraction,
  useUploadAttachment,
} from '../../features/assignments/api';
import { errorMessage } from '../../lib/api/client';
import type { Grade } from '../../lib/api/types';
import { ACCEPTED_FILE_TYPES, GRADES, MAX_FILES, MAX_PROMPT_CHARS, SUBJECT } from '../../lib/constants';

/**
 * Screen for confirming the recognized assignment (PROJECT.md §4.1 step 4). For images/PDFs, the content the AI read
 * (including figure descriptions) appears here for the student to edit before confirming. Only a confirmed assignment is
 * sent to the AI to create a roadmap.
 */
export function ConfirmPromptPage() {
  const { id = '' } = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  const uploadErrors = (location.state as { uploadErrors?: string[] } | null)?.uploadErrors ?? [];
  const assignment = useAssignment(id);
  const extraction = useExtraction(id);
  const confirm = useConfirmPrompt(id);
  const upload = useUploadAttachment(id);
  const removeFile = useDeleteAttachment(id);

  const [text, setText] = useState('');
  const [grade, setGrade] = useState<Grade>(6);
  const [initialised, setInitialised] = useState(false);
  const [edited, setEdited] = useState(false);

  const processing = extraction.data?.processing ?? false;

  useEffect(() => {
    const onJob = (event: Event) => {
      const job = (event as CustomEvent<{ type?: string; assignmentId?: string }>).detail;
      if (job.type === 'INGESTION' && job.assignmentId === id) void extraction.refetch();
    };
    window.addEventListener('study-guide-job', onJob);
    return () => window.removeEventListener('study-guide-job', onJob);
  }, [id, extraction.refetch]);

  useEffect(() => {
    if (!initialised && assignment.data) {
      setGrade(assignment.data.grade);
      setInitialised(true);
    }
  }, [initialised, assignment.data]);

  // Put the recognized content into the editor once processing finishes, unless the student already edited it.
  useEffect(() => {
    if (extraction.data && !extraction.data.processing && !edited) {
      setText(assignment.data?.confirmedPromptText ?? extraction.data.text ?? '');
    }
  }, [extraction.data, assignment.data, edited]);

  if (assignment.isPending || extraction.isPending) return <LoadingBlock />;
  if (assignment.isError) return <QueryError error={assignment.error} onRetry={() => assignment.refetch()} />;
  if (extraction.isError) return <QueryError error={extraction.error} onRetry={() => extraction.refetch()} />;

  const files = extraction.data.attachments;
  const isFileAssignment = assignment.data.inputType !== 'TEXT';
  const canAddFiles = isFileAssignment && assignment.data.status === 'DRAFT' && files.length < MAX_FILES;

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    confirm.mutate(
      { promptText: text, grade },
      { onSuccess: () => navigate(`/assignments/${id}`) },
    );
  }

  return (
    <div className="mx-auto max-w-2xl">
      <PageHeader title="Kiểm tra lại đề bài" description={assignment.data.title} />
      <Card>
        <form onSubmit={onSubmit} className="flex flex-col gap-4" noValidate>
          {uploadErrors.map((err) => (
            <Alert key={err} tone="error">
              {err}
            </Alert>
          ))}

          {isFileAssignment && (
            <div className="flex flex-col gap-3">
              <AttachmentList
                attachments={files}
                deletingId={removeFile.isPending ? removeFile.variables : undefined}
                onDelete={assignment.data.status === 'DRAFT' ? (fileId) => removeFile.mutate(fileId) : undefined}
              />
              {canAddFiles && (
                <div>
                  <label htmlFor="more-files" className="text-sm font-medium text-gray-800">
                    Thêm tệp
                  </label>
                  <input
                    id="more-files"
                    type="file"
                    accept={ACCEPTED_FILE_TYPES}
                    className="mt-1 block text-sm"
                    disabled={upload.isPending}
                    onChange={(e) => {
                      const file = e.target.files?.[0];
                      if (file) upload.mutate(file);
                      e.target.value = '';
                    }}
                  />
                </div>
              )}
              {upload.isError && <Alert tone="error">{errorMessage(upload.error)}</Alert>}
              {removeFile.isError && <Alert tone="error">{errorMessage(removeFile.error)}</Alert>}
              {files.length === 0 && <Alert tone="warning">Chưa có tệp nào. Em hãy thêm ảnh hoặc PDF của đề bài nhé.</Alert>}
            </div>
          )}

          {processing ? (
            <div className="flex items-center gap-3 rounded-lg bg-sky-50 p-4 text-sky-900" role="status">
              <Spinner small />
              <span className="text-sm">
                Đang đọc tệp của em… Trang scan và hình vẽ cần AI đọc nên có thể mất một lúc.
              </span>
            </div>
          ) : (
            <Alert tone="info">
              Em đọc kỹ và sửa nếu đề bị sai chính tả, thiếu chữ, sai cách xuống dòng của thơ hoặc mô tả hình chưa đúng. Lộ trình học chỉ dùng nội dung
              em xác nhận ở đây. Nhưng khi em hỏi trợ giảng, AI có thể xem lại chữ và mô tả hình đọc được từ tệp, kể cả đoạn em đã xoá. Nếu không muốn,
              em hãy xoá tệp đó.
            </Alert>
          )}

          {extraction.data.warnings.map((w) => (
            <Alert key={w} tone="warning">
              {w}
            </Alert>
          ))}

          <TextArea
            label="Nội dung đề bài"
            value={text}
            maxLength={MAX_PROMPT_CHARS + 2000}
            hint={`${text.length}/${MAX_PROMPT_CHARS} ký tự`}
            disabled={processing}
            onChange={(e) => {
              setText(e.target.value);
              setEdited(true);
            }}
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
            <div className="flex flex-col justify-end gap-1">
              <span className="text-sm font-medium text-gray-800">Môn học</span>
              <p className="flex min-h-11 items-center text-sm font-semibold text-accent-800">{SUBJECT}</p>
            </div>
          </div>
          {confirm.isError && <Alert tone="error">{errorMessage(confirm.error)}</Alert>}
          <div className="flex flex-wrap gap-2">
            <Button
              type="submit"
              loading={confirm.isPending}
              disabled={processing || !text.trim() || text.length > MAX_PROMPT_CHARS}
            >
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
