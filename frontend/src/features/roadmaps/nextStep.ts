import type { Step } from '../../lib/api/types';

/** The first step after `afterOrder` that is not done; else the first such step of the roadmap; else undefined (all done). */
export function nextStep(steps: Step[], afterOrder = 0): Step | undefined {
  const open = steps.filter((s) => s.status !== 'COMPLETED_BY_STUDENT').sort((a, b) => a.order - b.order);
  return open.find((s) => s.order > afterOrder) ?? open[0];
}
