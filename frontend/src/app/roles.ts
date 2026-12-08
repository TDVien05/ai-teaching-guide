import type { Role } from '../lib/api/types';

/** The workspace each role lands on. A new role adds its home here and a guarded route group in router.tsx. */
export const ROLE_HOME: Record<Role, string> = {
  STUDENT: '/',
  ADMIN: '/admin',
  TEACHER: '/teacher',
};
