import type { AssignmentStatus, StepStatus } from '../../lib/api/types';
import { ASSIGNMENT_STATUS_LABEL, STEP_STATUS_LABEL } from '../../lib/constants';
import { Badge } from '../ui';

export function StepStatusBadge({ status }: { status: StepStatus }) {
  const tone = status === 'COMPLETED_BY_STUDENT' ? 'emerald' : status === 'IN_PROGRESS' ? 'amber' : 'slate';
  return <Badge tone={tone}>{STEP_STATUS_LABEL[status]}</Badge>;
}

export function AssignmentStatusBadge({ status }: { status: AssignmentStatus }) {
  const tone = status === 'ROADMAP_READY' ? 'teal' : status === 'DRAFT' || status === 'NEEDS_CLARIFICATION' ? 'amber' : 'slate';
  return <Badge tone={tone}>{ASSIGNMENT_STATUS_LABEL[status]}</Badge>;
}
