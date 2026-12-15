// Data contract with the backend (docs/api.md). Keep in sync with the backend DTO records.

export type Grade = 6 | 7 | 8 | 9;

export type Role = 'STUDENT' | 'ADMIN' | 'TEACHER';

export interface User {
  id: string;
  username: string;
  displayName: string;
  role: Role;
  /** Null for admins and teachers. */
  grade: Grade | null;
  hasEmail: boolean;
  createdAt: string;
  /** False for a student who has not chosen a grade yet; they must finish the profile step first. */
  profileComplete?: boolean;
}

export interface TeacherClass {
  id: string;
  name: string;
  joinCode: string;
  memberCount: number;
  createdAt: string;
}

/** Everything a teacher may see about a member. `id` identifies the membership, only to remove it. */
export interface ClassMember {
  id: string;
  displayName: string;
  joinedAt: string;
}

export interface JoinedClass {
  id: string;
  name: string;
  teacherName: string;
  joinedAt: string;
}

export interface TeacherClasswork {
  id: string;
  title: string;
  content: string;
  dueAt: string | null;
  createdAt: string;
  submissionCount: number;
}

/** A current member and their submission to one assignment; both are null until they submit. */
export interface ClassSubmissionStatus {
  /** Identifies the membership, not the student's account. */
  memberId: string;
  displayName: string;
  joinedAt: string;
  submittedAt: string | null;
  content: string | null;
}

export interface ClassworkItem {
  id: string;
  title: string;
  className: string;
  dueAt: string | null;
  createdAt: string;
  submittedAt: string | null;
}

export interface Classwork {
  id: string;
  title: string;
  className: string;
  content: string;
  dueAt: string | null;
  submission: string | null;
  submittedAt: string | null;
}

export interface DraftText {
  text: string;
  warnings: string[];
}

export type UploadStep =
  'RECEIVE' | 'CHECK_TYPE' | 'SAFETY_SCAN' | 'CHECK_PDF' | 'STORE';

export interface LibraryDocument {
  id: string;
  title: string;
  grade: Grade;
  /** Null until processing succeeds, like the page count. */
  mediaType: string | null;
  sizeBytes: number;
  pageCount: number | null;
  status: 'PROCESSING' | 'READY' | 'FAILED';
  /** Every processing task in order; its length is the total. */
  steps: UploadStep[];
  stepsDone: number;
  /** The running or failed task; null when ready. */
  currentStep: UploadStep | null;
  errorCode: string | null;
  errorMessage: string | null;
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

export type ExtractionStatus = 'PENDING' | 'PROCESSING' | 'DONE' | 'NEEDS_MANUAL_INPUT' | 'FAILED';
export type PageKind = 'TEXT' | 'SCANNED' | 'MIXED' | 'IMAGE' | 'EMPTY';

export interface AttachmentPageInfo {
  pageNumber: number;
  kind: PageKind;
  textMethod: 'TEXT_LAYER' | 'VISION' | 'NONE';
  hasFigures: boolean;
  charCount: number;
}

export interface Attachment {
  id: string;
  mediaType: string;
  sizeBytes: number;
  pageCount: number | null;
  scanStatus: 'PENDING' | 'CLEAN' | 'REJECTED';
  extractionStatus: ExtractionStatus;
  warnings: string[];
  pages: AttachmentPageInfo[];
  chunks: number;
  chunksEmbedded: number;
  fileDeleted: boolean;
  expiresAt: string | null;
  createdAt: string;
}

export interface Extraction {
  assignmentId: string;
  inputType: InputType;
  text: string | null;
  warnings: string[];
  requiresConfirmation: boolean;
  processing: boolean;
  attachments: Attachment[];
}

export interface SearchHit {
  assignmentId: string;
  title: string;
  subject: string | null;
  grade: Grade;
  status: AssignmentStatus;
  updatedAt: string;
  source: 'PROMPT' | 'ATTACHMENT';
  pageNumber: number | null;
  contentType: 'TEXT' | 'FIGURE';
  snippet: string;
  matchedBy: ('KEYWORD' | 'SEMANTIC')[];
  score: number;
}

export interface SearchResponse {
  query: string;
  mode: 'HYBRID' | 'KEYWORD_ONLY';
  hits: SearchHit[];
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
  embeddingConfigured: boolean;
  language: string;
}

export type FeedbackCategory = 'ANSWER_LEAK' | 'WRONG_CONTENT' | 'SAFETY' | 'BUG' | 'OTHER';

/** A teacher's feedback about the system, as an admin sees it: the sender is only a role. */
export interface StaffFeedback {
  category: 'BUG' | 'OTHER';
  comment: string;
  senderRole: 'TEACHER';
  createdAt: string;
}

/** One weekly session of a class. Times are "HH:mm:ss" wall-clock times; weekday is 1 (Monday) to 7 (Sunday). */
export interface ScheduleItem {
  id: string;
  weekday: number;
  startTime: string;
  endTime: string;
  startsOn: string;
  endsOn: string;
  room: string | null;
  note: string | null;
  /** The session exists as a recurring event in the teacher's Google Calendar. */
  synced: boolean;
}

export interface GoogleStatus {
  configured: boolean;
  linked: boolean;
}
