import type { AssignmentStatus, Grade, StepStatus } from './api/types';

export const GRADES: Grade[] = [6, 7, 8, 9];

/** The only supported subject. Must stay in sync with backend/src/main/java/com/aistudyguide/services/assignment/Subjects.java */
export const SUBJECT = 'Ngữ văn';

export const MAX_PROMPT_CHARS = 8000;

/** Keep in sync with UPLOAD_MAX_FILE_MB / UPLOAD_MAX_FILES_PER_ASSIGNMENT (the backend is still the main check). */
export const MAX_FILE_MB = 10;
export const MAX_FILES = 5;
/** Keep in sync with LIBRARY_MAX_FILE_MB (admin documents). */
export const LIBRARY_MAX_FILE_MB = 50;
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
