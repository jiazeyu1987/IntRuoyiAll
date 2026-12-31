type InspectionValue = { judgement?: string; itemResult?: string; measuredValue?: string; sampleNo?: number }

export type ReleaseJudgement = '合格' | '不合格' | '待判定'

const passValues = new Set(['合格', '通过', '是', 'OK', 'PASS', 'SUCCESS', 'TRUE'])
const failValues = new Set(['不合格', '不通过', '否', 'NG', 'FAIL', 'FAILED', 'FAILURE', 'FALSE', 'ERROR'])

const classify = (value?: string): ReleaseJudgement => {
  const text = String(value ?? '').trim().toUpperCase()
  if (failValues.has(text)) return '不合格'
  if (passValues.has(text)) return '合格'
  return '待判定'
}

export const summarizeReleaseJudgements = (items: InspectionValue[], incomplete = false): ReleaseJudgement => {
  const values = items.map(item => classify(item.judgement))
  if (values.includes('不合格')) return '不合格'
  if (incomplete || !values.length || values.includes('待判定')) return '待判定'
  return '合格'
}

export const isReleaseInspectionIncomplete = (submission: { taskStatus?: string; qaConcessionClosed?: boolean }) =>
  submission.taskStatus !== 'CONFIRMED' && !(submission.taskStatus === 'SUBMITTED' && submission.qaConcessionClosed)

export const releaseMeasurementText = (items: InspectionValue[]) => {
  const measurements = items.map(item => String(item.measuredValue || item.itemResult || '').trim())
    .filter(value => value && classify(value) === '待判定')
  return measurements.length ? measurements.join('，') : '—'
}

export const releaseRawEvidenceText = (items: InspectionValue[]) => items.map((item, index) => {
  const values = [item.measuredValue, item.itemResult, item.judgement]
    .filter(value => value != null && String(value).trim()).map(value => String(value))
  return `样本 ${item.sampleNo ?? index + 1} ${[...new Set(values)].join(' / ') || '未记录'}`
}).join('；')

// 记录表按工序、检验项目、提交顺序排列。只对连续的同一项目跨行显示判定。
export const mergeReleaseItemJudgements = <
  T extends { sequenceText: string; itemIdentityKey: string; judgementText: string }
>(rows: T[]) => {
  const result = rows.map(row => ({ ...row, isJudgementFirstRow: false, judgementRowSpan: 1 }))
  let start = 0
  while (start < rows.length) {
    const first = rows[start]
    let end = start + 1
    while (end < rows.length && rows[end].sequenceText === first.sequenceText &&
      rows[end].itemIdentityKey === first.itemIdentityKey) end++
    const group = rows.slice(start, end)
    const judgement = summarizeReleaseJudgements(group.map(row => ({ judgement: row.judgementText })))
    for (let index = start; index < end; index++) {
      result[index].judgementText = judgement
      result[index].isJudgementFirstRow = index === start
      result[index].judgementRowSpan = end - start
    }
    start = end
  }
  return result
}
