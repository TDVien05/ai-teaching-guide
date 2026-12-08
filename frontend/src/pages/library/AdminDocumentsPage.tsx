import { List, Plus, Search } from 'lucide-react';
import { useState } from 'react';
import { DocumentGroup } from '../../components/library/DocumentGroup';
import { UploadDocumentDialog } from '../../components/library/UploadDocumentDialog';
import { QueryError } from '../../components/common/QueryError';
import { Alert, Button, EmptyState, Input, LoadingBlock, Select } from '../../components/ui';
import { useBuildGraph, useDeleteDocument, useLibraryDocuments } from '../../features/library/api';
import { errorMessage } from '../../lib/api/client';
import type { Grade, LibraryDocument } from '../../lib/api/types';
import { GRADES } from '../../lib/constants';

/** Lower-case without Vietnamese diacritics, so "que huong" finds "quê hương". */
function fold(text: string): string {
  return text.normalize('NFD').replace(/\p{Diacritic}/gu, '').replace(/đ/gi, 'd').toLowerCase();
}

export function AdminDocumentsPage() {
  const documents = useLibraryDocuments();
  const remove = useDeleteDocument();
  const buildGraph = useBuildGraph();
  const [search, setSearch] = useState('');
  const [gradeFilter, setGradeFilter] = useState<Grade | 'ALL'>('ALL');
  /** The grade preselected in the upload panel; null while the panel is closed. */
  const [uploadGrade, setUploadGrade] = useState<Grade | null>(null);
  const [uploadedTitle, setUploadedTitle] = useState<string>();

  const all = documents.data ?? [];
  const query = fold(search.trim());
  const visible = all.filter((d) => (gradeFilter === 'ALL' || d.grade === gradeFilter) && fold(d.title).includes(query));
  const groups = GRADES.map((grade) => ({ grade, items: visible.filter((d) => d.grade === grade) })).filter((g) => g.items.length > 0);

  function openUpload(grade: Grade) {
    setUploadedTitle(undefined);
    setUploadGrade(grade);
  }

  function onDelete(document: LibraryDocument) {
    if (!window.confirm(`Xóa tài liệu “${document.title}”? Tệp sẽ bị xóa hẳn.`)) return;
    setUploadedTitle(undefined);
    remove.mutate(document.id);
  }

  function onBuildGraph(document: LibraryDocument) {
    const pages = document.pageCount ?? 0;
    if (!window.confirm(`Đưa “${document.title}” vào đồ thị tri thức? AI sẽ đọc tối đa ${pages} trang (tốn phí), ảnh trang được gửi tới dịch vụ AI.`)) return;
    setUploadedTitle(undefined);
    buildGraph.mutate(document.id);
  }

  const uploadButton = (
    <Button onClick={() => openUpload(gradeFilter === 'ALL' ? 6 : gradeFilter)}>
      <Plus aria-hidden className="h-4 w-4" /> Tải tài liệu
    </Button>
  );

  return (
    <div className="flex min-h-full flex-col">
      <header className="border-b border-hairline px-4 pt-4 sm:px-6">
        <p className="text-xs text-gray-500">Không gian quản trị <span aria-hidden>/</span> Tài liệu</p>
        <h1 className="mt-1 text-xl font-semibold tracking-tight text-gray-900">Tải tài liệu lên</h1>
        <p className="mt-1 text-sm text-gray-600">Tài liệu tải lên được AI đọc và đưa vào đồ thị tri thức. Học sinh không xem được tệp; khi trò chuyện, trợ giảng dùng thông tin trong đồ thị (tên bài, văn bản, câu hỏi).</p>
        {/* One view for now; more views become tabs here. */}
        <p className="mt-3 inline-flex items-center gap-2 border-b-2 border-accent-700 pb-2 text-sm font-semibold text-gray-900">
          <List aria-hidden className="h-4 w-4" /> Danh sách
        </p>
      </header>

      <div className="flex flex-wrap items-center gap-2 border-b border-hairline px-4 py-3 sm:px-6">
        <div className="relative w-full sm:w-64">
          <Search aria-hidden className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-gray-400" />
          <Input type="search" aria-label="Tìm theo tên tài liệu" placeholder="Tìm theo tên tài liệu" value={search} onChange={(e) => setSearch(e.target.value)} className="pl-9 text-sm" />
        </div>
        <Select aria-label="Lọc theo lớp" value={gradeFilter} onChange={(e) => setGradeFilter(e.target.value === 'ALL' ? 'ALL' : (Number(e.target.value) as Grade))} className="w-auto text-sm">
          <option value="ALL">Tất cả lớp</option>
          {GRADES.map((g) => (
            <option key={g} value={g}>Lớp {g}</option>
          ))}
        </Select>
        {documents.isSuccess && <span className="text-sm text-gray-500">{visible.length} / {all.length} tài liệu</span>}
        <div className="ml-auto">{uploadButton}</div>
      </div>

      <div className="flex flex-1 flex-col gap-5 px-4 py-4 sm:px-6">
        {uploadedTitle && <Alert tone="success">Đã nhận tệp “{uploadedTitle}”. Xem tiến trình xử lý trong danh sách.</Alert>}
        {remove.isError && <Alert tone="error">{errorMessage(remove.error)}</Alert>}
        {buildGraph.isError && <Alert tone="error">{errorMessage(buildGraph.error)}</Alert>}
        {documents.isPending ? (
          <LoadingBlock />
        ) : documents.isError ? (
          <QueryError error={documents.error} onRetry={() => documents.refetch()} />
        ) : all.length === 0 ? (
          <EmptyState title="Chưa có tài liệu nào">Bấm “Tải tài liệu” để thêm tệp PDF đầu tiên.</EmptyState>
        ) : groups.length === 0 ? (
          <EmptyState title="Không tìm thấy tài liệu phù hợp">Thử từ khóa khác hoặc chọn “Tất cả lớp”.</EmptyState>
        ) : (
          groups.map(({ grade, items }) => (
            <DocumentGroup key={grade} grade={grade} documents={items} deleting={remove.isPending} onDelete={onDelete} onBuildGraph={onBuildGraph} onAdd={openUpload} />
          ))
        )}
      </div>

      {uploadGrade !== null && (
        <UploadDocumentDialog
          initialGrade={uploadGrade}
          onClose={() => setUploadGrade(null)}
          onUploaded={(title) => {
            // Clear the filters so the new document is visible.
            setSearch('');
            setGradeFilter('ALL');
            setUploadedTitle(title);
          }}
        />
      )}
    </div>
  );
}
