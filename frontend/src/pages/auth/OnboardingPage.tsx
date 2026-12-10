import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { Enter } from '../../components/motion/gsapMotion';
import { Wordmark } from '../../components/common/Wordmark';
import { Alert, Button, Card, LoadingBlock, TextField } from '../../components/ui';
import { useLogout, useMe, useUpdateProfile } from '../../features/auth/api';
import { ApiError, errorMessage } from '../../lib/api/client';
import type { Grade } from '../../lib/api/types';
import { GRADES } from '../../lib/constants';
import { cn } from '../../lib/utils';

/** The profile step every new student finishes before using the app: a nickname and a grade. */
export function OnboardingPage() {
  const me = useMe();
  const update = useUpdateProfile();
  const logout = useLogout();
  const navigate = useNavigate();
  const [displayName, setDisplayName] = useState(me.data?.displayName ?? '');
  const [grade, setGrade] = useState<Grade | null>(me.data?.grade ?? null);
  const fieldErrors = update.error instanceof ApiError ? update.error.fieldErrors ?? {} : {};

  if (!me.data) return <LoadingBlock />;

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    if (!grade) return;
    update.mutate({ displayName: displayName.trim(), grade }, { onSuccess: () => navigate('/', { replace: true }) });
  }

  return (
    <div className="flex min-h-dvh flex-col bg-gray-100">
      <header className="flex items-center justify-between px-5 py-4 sm:px-8">
        <Wordmark className="h-[20px] text-gray-900" />
        <button
          type="button"
          className="rounded-full px-3 py-1.5 text-[13px] font-medium text-gray-500 transition hover:bg-fill hover:text-gray-900"
          onClick={() => logout.mutate(undefined, { onSettled: () => navigate('/login', { replace: true }) })}
          disabled={logout.isPending}
        >
          Đăng xuất
        </button>
      </header>
      <main id="main" className="flex flex-1 items-center justify-center px-4 pb-16">
        <Enter className="w-full max-w-md">
          <p className="text-center text-[13px] font-semibold uppercase tracking-[0.08em] text-accent-800">Một bước nữa thôi</p>
          <h1 className="mt-2 text-center text-[28px] font-semibold leading-tight tracking-[-0.03em] text-gray-900 sm:text-[34px]">
            Hoàn thiện hồ sơ của em
          </h1>
          <p className="mx-auto mt-3 max-w-sm text-center text-[15px] leading-6 text-gray-600">
            Trợ giảng cần biết em học lớp mấy để gợi ý đúng chương trình.
          </p>
          <Card className="mt-8">
            <form onSubmit={onSubmit} className="flex flex-col gap-5" noValidate>
              <TextField
                label="Bút danh"
                hint="Tên hiển thị trong ứng dụng, ví dụ: Mèo Con. Không nên dùng tên thật."
                value={displayName}
                maxLength={50}
                onChange={(e) => setDisplayName(e.target.value)}
                error={fieldErrors.displayName}
                required
              />
              <fieldset>
                <legend className="text-[13px] font-medium text-gray-700">Em đang học lớp</legend>
                <div className="mt-2 grid grid-cols-4 gap-2">
                  {GRADES.map((g) => (
                    <label
                      key={g}
                      className={cn(
                        'flex h-14 cursor-pointer select-none items-center justify-center rounded-2xl border text-[17px] font-semibold transition-all duration-200 ease-apple has-[:focus-visible]:ring-4 has-[:focus-visible]:ring-accent-700/30',
                        grade === g
                          ? 'border-accent-700 bg-accent-700 text-white shadow-[0_8px_20px_-8px_rgb(0_113_227/0.6)]'
                          : 'border-hairline bg-surface text-gray-900 hover:bg-gray-50 active:scale-[0.97]',
                      )}
                    >
                      <input type="radio" name="grade" value={g} checked={grade === g} onChange={() => setGrade(g)} className="sr-only" />
                      Lớp {g}
                    </label>
                  ))}
                </div>
                {fieldErrors.grade && <p className="mt-1 text-[13px] text-[#d70015] dark:text-[#ff8a80]">{fieldErrors.grade}</p>}
              </fieldset>
              {update.isError && !fieldErrors.displayName && !fieldErrors.grade && <Alert tone="error">{errorMessage(update.error)}</Alert>}
              <Button type="submit" loading={update.isPending} disabled={!displayName.trim() || !grade}>
                Bắt đầu học
              </Button>
            </form>
          </Card>
          <p className="mt-4 text-center text-xs text-gray-500">Em có thể đổi lại trong Cài đặt bất cứ lúc nào.</p>
        </Enter>
      </main>
    </div>
  );
}
