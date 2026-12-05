import { MorphIcon, type MorphIconProps } from 'morphicons/react';

/**
 * An icon that morphs into the next one when `icon` changes (morphicons, spring physics).
 * Icons are Lucide icon data imported from `lucide`, not `lucide-react` components.
 * It follows the OS reduced-motion setting: the swap is then instant.
 */
export function MorphingIcon({ spring = 'smooth', strokeWidth = 1.75, ...props }: MorphIconProps) {
  return <MorphIcon spring={spring} strokeWidth={strokeWidth} reducedMotion="user" {...props} />;
}
