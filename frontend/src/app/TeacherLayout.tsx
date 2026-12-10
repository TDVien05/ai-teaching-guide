import { ClipboardList, Users } from 'lucide-react';
import { WorkspaceLayout, type NavGroup } from '../components/common/WorkspaceLayout';
import { useTeacherClasses } from '../features/classes/api';

/** Teacher workspace: the two sections, with the class count, and the work area as its own card. */
export function TeacherLayout() {
  const classes = useTeacherClasses();

  const groups: NavGroup[] = [
    {
      title: 'Giảng dạy',
      entries: [
        { key: 'classes', to: '/teacher/classes', label: 'Lớp học', icon: Users, end: true, count: classes.data?.length },
        { key: 'assignments', to: '/teacher/assignments', label: 'Bài tập', icon: ClipboardList, end: true },
      ],
    },
  ];

  return <WorkspaceLayout variant="card" title="Không gian giảng viên" navLabel="Điều hướng giảng viên" groups={groups} />;
}
