/** 自然年加法与 Java LocalDate.plusYears 一致：闰日截到目标年二月末。 */
export function addNaturalYears(value: string, years: number): string {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) throw new Error('日期格式无效')
  const [year, month, day] = value.split('-').map(Number)
  const target = year + years
  const last = new Date(Date.UTC(target, month, 0)).getUTCDate()
  return `${target}-${String(month).padStart(2,'0')}-${String(Math.min(day,last)).padStart(2,'0')}`
}
export function initialExpiryFromEffectiveDate(value: string): string {
  const [year,month,day] = addNaturalYears(value,5).split('-').map(Number)
  const date = new Date(Date.UTC(year,month-1,day))
  date.setUTCDate(date.getUTCDate()-1)
  return date.toISOString().slice(0,10)
}
