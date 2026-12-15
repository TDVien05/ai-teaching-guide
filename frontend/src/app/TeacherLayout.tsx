import { CalendarDays, ClipboardList, MessageSquare, Users } from 'lucide-react';
import { WorkspaceLayout, type NavGroup } from '../components/common/WorkspaceLayout';
import { useTeacherClasses } from '../features/classes/api';

/** Teacher workspace: the two sections, with the class count. */
export function TeacherLayout() {
  const classes = useTeacherClasses();

  const groups: NavGroup[] = [
    {
      title: 'Giảng dạy',
      entries: [
        { key: 'classes', to: '/teacher/classes', label: 'Lớp học', icon: Users, end: true, count: classes.data?.length },
        { key: 'assignments', to: '/teacher/assignments', label: 'Bài tập', icon: ClipboardList, end: true },
        { key: 'schedule', to: '/teacher/schedule', label: 'Lịch dạy', icon: CalendarDays },
      ],
    },
    {
      title: 'Hỗ trợ',
      entries: [{ key: 'feedback', to: '/teacher/feedback', label: 'Góp ý hệ thống', icon: MessageSquare }],
    },
  ];

  return <WorkspaceLayout title="Không gian giảng viên" navLabel="Điều hướng giảng viên" groups={groups} />;
}
