import { errorMessage } from '../../lib/api/client';
import { Alert, Button } from '../ui';

export function QueryError({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  return (
    <div className="flex flex-col gap-3">
      <Alert tone="error" title="Không tải được dữ liệu">
        {errorMessage(error)}
      </Alert>
      {onRetry && (
        <div>
          <Button variant="secondary" onClick={onRetry}>
            Thử lại
          </Button>
        </div>
      )}
    </div>
  );
}
