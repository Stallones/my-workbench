/**
 * 兼容后端日期序列化格式的日期格式化：
 * - LocalDate 数组：[2026, 11, 10]
 * - 毫秒时间戳：1762732800000
 * - 字符串：YYYY-MM-DD / YYYY-MM-DDTHH:mm:ss
 * 空值返回 undefined。
 */
export function toDateString(value: unknown): string | undefined {
  if (value === null || value === undefined || value === '') {
    return undefined;
  }
  if (Array.isArray(value)) {
    if (value.length < 3) {
      return undefined;
    }
    const [year, month, day] = value.map(Number);
    if (
      !Number.isFinite(year) ||
      !Number.isFinite(month) ||
      !Number.isFinite(day)
    ) {
      return undefined;
    }
    return `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`;
  }
  if (typeof value === 'number') {
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) {
      return undefined;
    }
    return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
  }
  if (typeof value === 'string') {
    const matched = value.match(/^(\d{4}-\d{2}-\d{2})/);
    return matched?.[1] ?? value;
  }
  return undefined;
}
