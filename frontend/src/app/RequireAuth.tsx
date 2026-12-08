import { Navigate, Outlet, useLocation } from 'react-router';
import { QueryError } from '../components/common/QueryError';
import { LoadingBlock } from '../components/ui';
import { useMe } from '../features/auth/api';
import type { Role } from '../lib/api/types';
import { ROLE_HOME } from './roles';

/** Signed-in users with this role only; others are sent to their own workspace. */
export function RequireAuth({ role }: { role: Role }) {
  const me = useMe();
  const location = useLocation();
  if (me.isPending) return <LoadingBlock />;
  if (me.isError) return <QueryError error={me.error} onRetry={() => me.refetch()} />;
  // Visitors who open the home page see the landing page; deeper links go straight to sign-in.
  if (!me.data) return location.pathname === '/' ? <Navigate to="/welcome" replace /> : <Navigate to="/login" replace state={{ from: location.pathname }} />;
  if (me.data.role !== role) return <Navigate to={ROLE_HOME[me.data.role]} replace />;
  // An incomplete profile must be finished before anything else; a complete one has no use for the profile step.
  const onOnboarding = location.pathname === '/onboarding';
  if (me.data.profileComplete === false && !onOnboarding) return <Navigate to="/onboarding" replace />;
  if (me.data.profileComplete !== false && onOnboarding) return <Navigate to={ROLE_HOME[me.data.role]} replace />;
  return <Outlet />;
}

export function RedirectIfAuthenticated() {
  const me = useMe();
  if (me.isPending) return <LoadingBlock />;
  if (me.data) return <Navigate to={ROLE_HOME[me.data.role]} replace />;
  return <Outlet />;
}
