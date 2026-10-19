import type { AssignmentStatus, Grade, StepStatus } from './api/types';

export const GRADES: Grade[] = [6, 7, 8, 9];

/** Phải đồng bộ với backend/src/main/java/com/aistudyguide/assignment/Subjects.java */
export const SUBJECTS = [
  'Toán',
  'Ngữ văn',
  'Tiếng Anh',
  'Khoa học tự nhiên',
  'Vật lý',
  'Hóa học',
  'Sinh học',
  'Lịch sử và Địa lý',
  'Giáo dục công dân',
  'Tin học',
  'Công nghệ',
  'Nghệ thuật',
  'Giáo dục thể chất',
  'Hoạt động trải nghiệm',
  'Khác',
] as const;

export const UNKNOWN_SUBJECT = 'Chưa rõ';

export const MAX_PROMPT_CHARS = 8000;

/** Đồng bộ với UPLOAD_MAX_FILE_MB / UPLOAD_MAX_FILES_PER_ASSIGNMENT (backend vẫn là nơi kiểm tra chính). */
export const MAX_FILE_MB = 10;
export const MAX_FILES = 5;
export const ACCEPTED_FILE_TYPES = 'image/jpeg,image/png,image/webp,application/pdf';

export const STEP_STATUS_LABEL: Record<StepStatus, string> = {
  NOT_STARTED: 'Chưa bắt đầu',
  IN_PROGRESS: 'Đang làm',
  COMPLETED_BY_STUDENT: 'Em đã hoàn thành',
};

export const ASSIGNMENT_STATUS_LABEL: Record<AssignmentStatus, string> = {
  DRAFT: 'Chờ xác nhận đề',
  CONFIRMED: 'Đã xác nhận đề',
  NEEDS_CLARIFICATION: 'Cần làm rõ đề',
  ROADMAP_READY: 'Có lộ trình',
};
