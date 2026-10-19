// Hợp đồng dữ liệu với backend (docs/api.md). Giữ đồng bộ với các record DTO ở backend.

export type Grade = 6 | 7 | 8 | 9;

export interface User {
  id: string;
  username: string;
  displayName: string;
  grade: Grade;
  hasEmail: boolean;
  createdAt: string;
}

export type InputType = 'TEXT' | 'IMAGE' | 'PDF';
export type AssignmentStatus = 'DRAFT' | 'CONFIRMED' | 'NEEDS_CLARIFICATION' | 'ROADMAP_READY';
export type StepStatus = 'NOT_STARTED' | 'IN_PROGRESS' | 'COMPLETED_BY_STUDENT';

export interface ProgressSummary {
  totalSteps: number;
  completedSteps: number;
  hintsRequested: number;
}

export interface AssignmentSummary {
  id: string;
  title: string;
  subject: string | null;
  grade: Grade;
  inputType: InputType;
  status: AssignmentStatus;
  progress: ProgressSummary;
  createdAt: string;
  updatedAt: string;
}

export interface Step {
  id: string;
  order: number;
  title: string;
  objective: string;
  studentAction: string;
  guidingQuestion: string;
  selfCheck: string;
  status: StepStatus;
  hintLevel: number;
  hintsRequested: number;
  completedAt: string | null;
}

export interface Roadmap {
  id: string;
  schemaVersion: string;
  topic: string | null;
  learningGoal: string;
  version: number;
  createdAt: string;
  steps: Step[];
}

export interface AssignmentDetail {
  id: string;
  title: string;
  subject: string | null;
  grade: Grade;
  inputType: InputType;
  status: AssignmentStatus;
  draftPromptText: string | null;
  confirmedPromptText: string | null;
  confirmedAt: string | null;
  createdAt: string;
  updatedAt: string;
  roadmap: Roadmap | null;
}

export interface Extraction {
  assignmentId: string;
  inputType: InputType;
  text: string | null;
  warnings: string[];
  requiresConfirmation: boolean;
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface ChatMessage {
  id: string;
  sender: 'STUDENT' | 'TUTOR' | 'SYSTEM';
  body: string;
  feedbackType: 'QUESTION' | 'HINT' | 'FEEDBACK' | 'CLARIFY' | 'SAFETY' | null;
  hintLevel: number | null;
  createdAt: string;
}

export interface Statistics {
  totalAssignments: number;
  assignmentsWithRoadmap: number;
  totalSteps: number;
  stepsCompletedByStudent: number;
  hintsRequested: number;
  activeDaysLast30: number;
  bySubject: { subject: string; assignments: number }[];
  note: string;
}

export interface SystemStatus {
  status: string;
  llmConfigured: boolean;
  language: string;
}

export type FeedbackCategory = 'ANSWER_LEAK' | 'WRONG_CONTENT' | 'SAFETY' | 'BUG' | 'OTHER';
