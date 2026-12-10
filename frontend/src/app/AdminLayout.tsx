import { Upload } from 'lucide-react';
import { WorkspaceLayout, type NavGroup } from '../components/common/WorkspaceLayout';

const GROUPS: NavGroup[] = [
  {
    title: 'Quản trị',
    // Add an entry only when its page exists.
    entries: [{ key: 'documents', to: '/admin/documents', label: 'Tải tài liệu lên', icon: Upload }],
  },
];

export function AdminLayout() {
  return <WorkspaceLayout title="Không gian quản trị" navLabel="Điều hướng quản trị" groups={GROUPS} />;
}
