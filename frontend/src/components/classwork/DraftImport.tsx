import { FileText, FileType, Image, NotepadText } from 'lucide-react';
import { useState, type ChangeEvent } from 'react';
import { useExtractDraft } from '../../features/classwork/api';
import { errorMessage } from '../../lib/api/client';
import { Alert, Spinner } from '../ui';

const SOURCES = [
  { key: 'txt', label: 'Tệp .txt', accept: '.txt,text/plain', icon: NotepadText },
  { key: 'docx', label: 'Word (.docx)', accept: '.docx', icon: FileType },
  { key: 'pdf', label: 'PDF', accept: '.pdf,application/pdf', icon: FileText },
  { key: 'image', label: 'Ảnh chụp', accept: 'image/jpeg,image/png,image/webp', icon: Image },
] as const;

/** Text files are read in the browser; they never reach the server as files. */
function readText(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result).trim());
    reader.onerror = () => reject(reader.error);
    reader.readAsText(file, 'utf-8');
  });
}

/** Fills the assignment text from a file. Together with typing, this gives five ways to enter it. */
export function DraftImport({ onText }: { onText: (text: string) => void }) {
  const extract = useExtractDraft();
  const [warnings, setWarnings] = useState<string[]>([]);

  async function onPick(source: string, event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;
    setWarnings([]);
    extract.reset();
    if (source === 'txt') {
      const text = await readText(file);
      if (text) onText(text);
      else setWarnings(['Tệp không có chữ.']);
      return;
    }
    extract.mutate(file, {
      onSuccess: (draft) => {
        if (draft.text) onText(draft.text);
        setWarnings(draft.warnings.length > 0 || draft.text ? draft.warnings : ['Không đọc được chữ trong tệp.']);
      },
    });
  }

  return (
    <div className="flex flex-col gap-2">
      <p className="text-sm text-gray-600">Gõ hoặc dán vào ô đề bài, hoặc lấy chữ từ tệp rồi kiểm tra lại:</p>
      <div className="flex flex-wrap gap-2">
        {SOURCES.map(({ key, label, accept, icon: Icon }) => (
          <label
            key={key}
            className="flex min-h-10 cursor-pointer items-center gap-2 rounded-full bg-fill px-4 text-sm font-medium text-gray-800 transition hover:bg-black/[0.08] focus-within:ring-2 focus-within:ring-accent-700"
          >
            <Icon aria-hidden className="h-4 w-4" />
            {label}
            <input type="file" accept={accept} className="sr-only" disabled={extract.isPending} onChange={(e) => void onPick(key, e)} />
          </label>
        ))}
      </div>
      <p className="text-xs text-gray-500">Ảnh và PDF scan được gửi tới dịch vụ AI để chép lại chữ. Tệp không được lưu.</p>
      {extract.isPending && <Spinner label="Đang đọc tệp..." />}
      {extract.isError && <Alert tone="error">{errorMessage(extract.error)}</Alert>}
      {warnings.length > 0 && (
        <Alert tone="warning">
          <ul>
            {warnings.map((warning) => (
              <li key={warning}>{warning}</li>
            ))}
          </ul>
        </Alert>
      )}
    </div>
  );
}
