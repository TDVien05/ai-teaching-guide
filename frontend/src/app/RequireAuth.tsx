import { Navigate, Outlet, useLocation } from 'react-router';
import { QueryError } from '../components/QueryError';
import { LoadingBlock } from '../components/ui';
import { useMe } from '../features/auth/api';

export function RequireAuth() {
  const me = useMe();
  const location = useLocation();
  if (me.isPending) return <LoadingBlock />;
  if (me.isError) return <QueryError error={me.error} onRetry={() => me.refetch()} />;
  if (!me.data) return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  return <Outlet />;
}

export function RedirectIfAuthenticated() {
  const me = useMe();
  if (me.isPending) return <LoadingBlock />;
  if (me.data) return <Navigate to="/" replace />;
  return <Outlet />;
}
