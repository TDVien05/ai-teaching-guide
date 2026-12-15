import { useState } from 'react';
import { cn } from '../../lib/utils';

/**
 * Interface only: the marking matrix is not read or sent, and no AI grades anything. Turning this into a real feature
 * needs a specification change (PROJECT.md §1, 2026-12-08).
 */
export function GradingPlaceholder({ title }: { title: string }) {
  const [matrixName, setMatrixName] = useState('');
  const [autoGrade, setAutoGrade] = useState(false);

  return (
    <section aria-label={`Chấm bài: ${title}`} className="mt-4 flex flex-col gap-3 border-t border-hairline pt-4">
      <div className="flex items-center gap-2">
        <h4 className="text-sm font-semibold text-gray-900">Chấm bài</h4>
        <span className="rounded-full bg-[#ff9500]/12 px-2 py-0.5 text-[11px] font-semibold text-[#8a4b00] dark:text-[#ffb340]">Chưa hoạt động</span>
      </div>
      <label className="flex flex-col gap-1 text-sm text-gray-700">
        Ma trận chấm
        <input
          type="file"
          accept=".pdf,.docx,.xlsx,.xls,image/*"
          className="text-sm text-gray-600 file:mr-3 file:rounded-lg file:border file:border-gray-300 file:bg-surface file:text-gray-900 file:px-4 file:py-2 file:text-sm file:font-medium"
          onChange={(e) => setMatrixName(e.target.files?.[0]?.name ?? '')}
        />
      </label>
      {matrixName && <p className="text-xs text-gray-500">Đã chọn “{matrixName}”, nhưng tệp chưa được gửi hay lưu.</p>}
      <div className="flex items-center gap-3">
        <button
          type="button"
          role="switch"
          aria-checked={autoGrade}
          aria-label="AI tự động chấm"
          onClick={() => setAutoGrade((value) => !value)}
          className={cn('relative h-7 w-12 shrink-0 rounded-full transition', autoGrade ? 'bg-accent-700' : 'bg-gray-300')}
        >
          <span aria-hidden className={cn('absolute left-0.5 top-0.5 h-6 w-6 rounded-full bg-white shadow transition', autoGrade && 'translate-x-5')} />
        </button>
        <span className="text-sm text-gray-700">AI tự động chấm</span>
      </div>
      <p className="text-xs text-gray-500">Phần này mới có giao diện: AI chưa chấm bài và lựa chọn sẽ mất khi tải lại trang.</p>
    </section>
  );
}
