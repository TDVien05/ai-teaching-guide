import { Navigate, Outlet, useLocation } from 'react-router';
import { QueryError } from '../components/QueryError';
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
  if (!me.data) return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  if (me.data.role !== role) return <Navigate to={ROLE_HOME[me.data.role]} replace />;
  return <Outlet />;
}

export function RedirectIfAuthenticated() {
  const me = useMe();
  if (me.isPending) return <LoadingBlock />;
  if (me.data) return <Navigate to={ROLE_HOME[me.data.role]} replace />;
  return <Outlet />;
}
