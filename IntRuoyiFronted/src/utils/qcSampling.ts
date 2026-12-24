export const AQL_VALUES = [
  0.01, 0.015, 0.025, 0.04, 0.065, 0.1, 0.15, 0.25, 0.4, 0.65,
  1, 1.5, 2.5, 4, 6.5, 10, 15, 25, 40, 65, 100, 150, 250, 400, 650, 1000
] as const

const SAMPLE_CODES = 'ABCDEFGHJKLMNPQR'
const SAMPLE_SIZES = [2, 3, 5, 8, 13, 20, 32, 50, 80, 125, 200, 315, 500, 800, 1250, 2000]
const AQL_ANCHORS: Record<number, string> = {
  0.01: 'Q', 0.015: 'P', 0.025: 'N', 0.04: 'M', 0.065: 'L', 0.1: 'K',
  0.15: 'J', 0.25: 'H', 0.4: 'G', 0.65: 'F', 1: 'E', 1.5: 'D',
  2.5: 'C', 4: 'B', 6.5: 'A', 10: 'A', 15: 'A', 25: 'A', 40: 'A',
  65: 'A', 100: 'A', 150: 'A', 250: 'A', 400: 'A', 650: 'A', 1000: 'A'
}

export function adjustSampleSizeByAql(
  sampleCode: string,
  aql: number
): { sampleCode: string; sampleSize: number; arrow: 'UP' | 'DOWN' | 'NONE' } {
  if (!AQL_VALUES.some((value) => value === aql)) throw new Error('请选择GB/T 2828.1表2-A支持的AQL值')
  let index = SAMPLE_CODES.indexOf(sampleCode)
  if (index < 0) throw new Error(`无效的样本量字码：${sampleCode}`)
  const anchor = SAMPLE_CODES.indexOf(AQL_ANCHORS[aql])
  let arrow: 'UP' | 'DOWN' | 'NONE' = 'NONE'
  while (true) {
    const offset = index - anchor
    if (offset === 0 || (offset >= 3 && offset <= 10)) break
    const direction = offset < 0 || offset === 2 ? 'DOWN' : 'UP'
    if (arrow === 'NONE') arrow = direction
    index += direction === 'DOWN' ? 1 : -1
    if (index < 0 || index >= SAMPLE_CODES.length) throw new RangeError(`AQL箭头超出标准字码范围：${sampleCode}/${aql}`)
  }
  return { sampleCode: SAMPLE_CODES[index], sampleSize: SAMPLE_SIZES[index], arrow }
}
