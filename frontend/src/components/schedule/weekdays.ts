/** ISO weekdays: 1 = Monday ... 7 = Sunday. */
export const WEEKDAYS = [
  { value: 1, short: 'T2', name: 'Thứ hai' },
  { value: 2, short: 'T3', name: 'Thứ ba' },
  { value: 3, short: 'T4', name: 'Thứ tư' },
  { value: 4, short: 'T5', name: 'Thứ năm' },
  { value: 5, short: 'T6', name: 'Thứ sáu' },
  { value: 6, short: 'T7', name: 'Thứ bảy' },
  { value: 7, short: 'CN', name: 'Chủ nhật' },
] as const;

/** The ISO weekday of a "YYYY-MM-DD" date, read as a calendar date (no timezone shift). */
export function weekdayOf(date: string): number {
  const [y, m, d] = date.split('-').map(Number);
  return ((new Date(y, m - 1, d).getDay() + 6) % 7) + 1;
}

/** Does a given weekday occur between two "YYYY-MM-DD" dates (inclusive)? Any 7 days contain every weekday. */
export function occursBetween(weekday: number, from: string, to: string): boolean {
  const [y, m, d] = from.split('-').map(Number);
  for (let i = 0; i < 7; i++) {
    const day = new Date(y, m - 1, d + i);
    const iso = `${day.getFullYear()}-${String(day.getMonth() + 1).padStart(2, '0')}-${String(day.getDate()).padStart(2, '0')}`;
    if (iso > to) return false;
    if (((day.getDay() + 6) % 7) + 1 === weekday) return true;
  }
  return false;
}

/** "HH:mm:ss" from the API to the "HH:mm" that time inputs and requests use. */
export const hhmm = (time: string) => time.slice(0, 5);

/** The message for an invalid session, or ''. Pass `weekly` for a series: its weekdays and date range are checked too. */
export function checkSession(startTime: string, endTime: string, weekly?: { days: number[]; from: string; to: string }): string {
  if (endTime <= startTime) return 'Giờ kết thúc phải sau giờ bắt đầu.';
  if (!weekly) return '';
  if (weekly.days.length === 0) return 'Thầy/cô hãy chọn ít nhất một thứ trong tuần.';
  if (weekly.to < weekly.from) return 'Ngày kết thúc phải sau hoặc trùng ngày bắt đầu.';
  const missing = weekly.days.find((day) => !occursBetween(day, weekly.from, weekly.to));
  if (missing) return `Khoảng ngày này không có buổi nào vào ${WEEKDAYS[missing - 1].name.toLowerCase()}.`;
  return '';
}
