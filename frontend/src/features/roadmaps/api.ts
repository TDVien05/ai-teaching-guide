import { useMutation, useQueryClient } from '@tanstack/react-query';
import { api } from '../../lib/api/client';
import type { AssignmentDetail, StepStatus } from '../../lib/api/types';
import { assignmentKeys } from '../assignments/api';

export function useCreateRoadmap(assignmentId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: () =>
      api<AssignmentDetail>(`/assignments/${encodeURIComponent(assignmentId)}/roadmap`, { method: 'POST' }),
    onSuccess: (detail) => {
      qc.setQueryData(assignmentKeys.detail(assignmentId), detail);
      qc.invalidateQueries({ queryKey: assignmentKeys.all });
    },
  });
}

export function useUpdateStepProgress(assignmentId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ stepId, status }: { stepId: string; status: StepStatus }) =>
      api<{ stepId: string; status: StepStatus; completedAt: string | null }>(`/steps/${encodeURIComponent(stepId)}/progress`, {
        method: 'PATCH',
        body: { status },
      }),
    onSuccess: (saved) => {
      // Show the saved status even if the reload below fails.
      qc.setQueryData<AssignmentDetail>(assignmentKeys.detail(assignmentId), (old) =>
        old?.roadmap
          ? {
              ...old,
              roadmap: {
                ...old.roadmap,
                steps: old.roadmap.steps.map((s) =>
                  s.id === saved.stepId ? { ...s, status: saved.status, completedAt: saved.completedAt } : s,
                ),
              },
            }
          : old,
      );
      qc.invalidateQueries({ queryKey: assignmentKeys.detail(assignmentId) });
      qc.invalidateQueries({ queryKey: assignmentKeys.all });
      qc.invalidateQueries({ queryKey: ['statistics'] });
    },
  });
}
