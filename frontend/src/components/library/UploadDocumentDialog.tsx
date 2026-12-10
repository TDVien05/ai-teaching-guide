import { X } from 'lucide-react';
import { useId, useLayoutEffect, useRef, useState, type FormEvent } from 'react';
import { useLibraryDocuments, useUploadDocument } from '../../features/library/api';
import { errorMessage } from '../../lib/api/client';
import type { Grade } from '../../lib/api/types';
import { GRADES, LIBRARY_MAX_FILE_MB } from '../../lib/constants';
import { animateIn } from '../motion/gsapMotion';
import { Alert, Button, SelectField, TextField } from '../ui';
import { GraphResult, progressSummary, ProgressTrack, UploadTaskList } from './UploadProgress';

interface UploadDocumentDialogProps {
  initialGrade: Grade;
  onClose: () => void;
  /** The server has the file; processing continues even if the panel is closed. */
  onUploaded: (title: string) => void;
}

/** Side panel for uploading a document and following its tasks. A native modal dialog keeps focus inside and restores it on close. */
export function UploadDocumentDialog({ initialGrade, onClose, onUploaded }: UploadDocumentDialogProps) {
  const upload = useUploadDocument();
  const documents = useLibraryDocuments();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const headingId = useId();
  const [title, setTitle] = useState('');
  const [grade, setGrade] = useState<Grade>(initialGrade);
  const [file, setFile] = useState<File | null>(null);
  const [fileError, setFileError] = useState<string>();

  // The polled list has the latest state; the upload response is the first one.
  const accepted = upload.data && (documents.data?.find((d) => d.id === upload.data.id) ?? upload.data);

  function startAnother() {
    upload.reset();
    setTitle('');
    setFile(null);
  }

  // A layout effect, so close() runs while the dialog is still in the page and focus returns to the opener.
  useLayoutEffect(() => {
    const dialog = dialogRef.current!;
    dialog.showModal();
    animateIn(dialog, 'panel');
    return () => dialog.close();
  }, []);

  function pickFile(picked: File | null) {
    upload.reset();
    const tooBig = picked !== null && picked.size > LIBRARY_MAX_FILE_MB * 1024 * 1024;
    setFileError(tooBig ? `Tệp lớn hơn ${LIBRARY_MAX_FILE_MB} MB.` : undefined);
    setFile(tooBig ? null : picked);
  }

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    if (!file) return;
    upload.mutate({ title: title.trim(), grade, file }, { onSuccess: () => onUploaded(title.trim()) });
  }

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={headingId}
      onCancel={(e) => {
        // Escape. While the file is being sent the panel stays open; closing would hide whether it arrived.
        e.preventDefault();
        if (!upload.isPending) onClose();
      }}
      className="fixed inset-y-0 left-auto right-0 m-0 h-dvh max-h-none w-full max-w-md border-l border-hairline bg-surface p-0 shadow-apple-lg backdrop:bg-black/30 backdrop:backdrop-blur-sm"
    >
      <form onSubmit={onSubmit} className="flex h-full flex-col" noValidate>
        <div className="flex items-center justify-between gap-3 border-b border-hairline px-5 py-4">
          <h2 id={headingId} className="text-[17px] font-semibold tracking-tight text-gray-900">{accepted ? 'Tiến trình tải lên' : 'Tải tài liệu mới'}</h2>
          <button type="button" aria-label="Đóng" disabled={upload.isPending} onClick={onClose} className="flex h-9 w-9 items-center justify-center rounded-full text-gray-500 transition hover:bg-fill disabled:opacity-40">
            <X aria-hidden className="h-5 w-5" />
          </button>
        </div>
        {accepted ? (
          <div className="flex flex-1 flex-col gap-4 overflow-y-auto px-5 py-5">
            <p className="break-words font-semibold text-gray-900">{accepted.title}</p>
            <p aria-live="polite" className="text-sm text-gray-700">{progressSummary(accepted)}</p>
            <ProgressTrack done={accepted.stepsDone} total={accepted.steps.length} failed={accepted.status === 'FAILED'} label="Tiến trình xử lý" />
            <UploadTaskList document={accepted} />
            {accepted.status === 'FAILED' && <Alert tone="error">{accepted.errorMessage}</Alert>}
            {accepted.status === 'STORED' && accepted.errorMessage && <Alert tone="warning">{accepted.errorMessage}</Alert>}
            <GraphResult document={accepted} />
            {accepted.status === 'PROCESSING' && <p className="text-xs text-gray-500">Bạn có thể đóng khung này, hệ thống vẫn tiếp tục xử lý. Tiến trình cũng hiện trong danh sách.</p>}
          </div>
        ) : (
        <div className="flex flex-1 flex-col gap-4 overflow-y-auto px-5 py-5">
          <TextField label="Tên tài liệu" name="title" maxLength={200} value={title} onChange={(e) => { upload.reset(); setTitle(e.target.value); }} required />
          <SelectField label="Lớp" name="grade" value={grade} onChange={(e) => setGrade(Number(e.target.value) as Grade)}>
            {GRADES.map((g) => (
              <option key={g} value={g}>Lớp {g}</option>
            ))}
          </SelectField>
          <TextField
            label="Tệp PDF"
            name="file"
            type="file"
            accept="application/pdf,.pdf"
            error={fileError}
            hint={`Tệp PDF tối đa ${LIBRARY_MAX_FILE_MB} MB. Sau khi lưu, ảnh từng trang được gửi tới dịch vụ AI để dựng đồ thị tri thức (mỗi trang tốn phí). Chỉ tải lên tài liệu bạn được phép sử dụng theo cách này.`}
            onChange={(e) => pickFile(e.target.files?.[0] ?? null)}
          />
          {upload.isPending && (
            <div className="flex flex-col gap-2">
              <p className="text-sm text-gray-700">
                {upload.transferPercent < 100 ? `Đang gửi tệp: ${upload.transferPercent}%` : 'Đã gửi xong, đang chờ máy chủ nhận tệp'}
              </p>
              <ProgressTrack done={upload.transferPercent} total={100} label="Tiến trình gửi tệp" />
            </div>
          )}
          {upload.isError && <Alert tone="error">{errorMessage(upload.error)}</Alert>}
        </div>
        )}
        <div className="flex justify-end gap-2 border-t border-hairline px-5 py-4">
          {accepted ? (
            <>
              <Button key="another" type="button" variant="secondary" onClick={startAnother}>Tải tài liệu khác</Button>
              <Button key="done" type="button" onClick={onClose}>Đóng khung</Button>
            </>
          ) : (
            <>
              <Button key="cancel" type="button" variant="secondary" disabled={upload.isPending} onClick={onClose}>Hủy</Button>
              <Button key="submit" type="submit" loading={upload.isPending} disabled={!title.trim() || !file}>Tải lên</Button>
            </>
          )}
        </div>
      </form>
    </dialog>
  );
}
