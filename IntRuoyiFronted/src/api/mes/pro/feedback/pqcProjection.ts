import type {
  FrontlinePqcProcessVO,
  FrontlinePqcTaskOptionVO
} from './index'

export type FrontlinePqcBusinessDateResponse = string | [number, number, number] | number[]

export type FrontlinePqcTaskOptionResponseVO = Omit<FrontlinePqcTaskOptionVO, 'businessDate'> & {
  businessDate: FrontlinePqcBusinessDateResponse
}

export type FrontlinePqcProcessResponseVO = Omit<FrontlinePqcProcessVO, 'pqcTaskOptions'> & {
  pqcTaskOptions: FrontlinePqcTaskOptionResponseVO[]
}

const BUSINESS_DATE_PATTERN = /^(\d{4})-(\d{2})-(\d{2})$/

const isValidBusinessDate = (year: number, month: number, day: number) => {
  if (
    ![year, month, day].every(Number.isInteger) ||
    year < 1 ||
    month < 1 ||
    month > 12 ||
    day < 1
  ) {
    return false
  }
  const date = new Date(0)
  date.setUTCHours(0, 0, 0, 0)
  date.setUTCFullYear(year, month - 1, day)
  return (
    date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day
  )
}

const formatBusinessDate = (year: number, month: number, day: number) =>
  `${String(year).padStart(4, '0')}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`

export const formatPqcBusinessDate = (value: FrontlinePqcBusinessDateResponse) => {
  const parts =
    typeof value === 'string'
      ? BUSINESS_DATE_PATTERN.exec(value)?.slice(1).map(Number)
      : Array.isArray(value) && value.length === 3
        ? value
        : undefined
  if (!parts || !isValidBusinessDate(parts[0], parts[1], parts[2])) return undefined
  return formatBusinessDate(parts[0], parts[1], parts[2])
}

const normalizePqcBusinessDate = (value: FrontlinePqcBusinessDateResponse, pqcTaskId: number) => {
  const date = formatPqcBusinessDate(value)
  if (!date) {
    console.error('PQC任务业务日期无效', { pqcTaskId, value })
    throw new Error('PQC任务的业务日期信息有误，无法加载任务，请联系管理员核对。')
  }
  return date
}

const normalizePqcTaskOption = (
  option: FrontlinePqcTaskOptionResponseVO
): FrontlinePqcTaskOptionVO => ({
  ...option,
  businessDate: normalizePqcBusinessDate(option.businessDate, option.pqcTaskId)
})

const comparePqcTaskOptions = (left: FrontlinePqcTaskOptionVO, right: FrontlinePqcTaskOptionVO) =>
  left.businessDate.localeCompare(right.businessDate) ||
  left.ruleSort - right.ruleSort ||
  left.roundNo - right.roundNo ||
  left.pqcTaskId - right.pqcTaskId

export const commonPqcDisplayName = (name: string) => {
  const normalized = name.trim()
  if (['小包装', '初包装', '初包装过程检验规程', '美联初包装', '美联初包装过程检验规程'].includes(normalized)) {
    return '小包装'
  }
  if (['中大包装', '大中包装', '大中包装过程检验规程'].includes(normalized)) {
    return '中大包装'
  }
  return name
}

const resolvePqcProcessSourceSort = (process: FrontlinePqcProcessVO) =>
  process.regulationSourceType === 'COMMON_PACKAGING' ? 1 : 0

const resolveCommonPackagingProcessSort = (process: FrontlinePqcProcessVO) => {
  if (process.qaProcessName === '小包装') {
    return 1
  }
  if (process.qaProcessName === '中大包装') {
    return 2
  }
  return 3
}

const comparePqcProcesses = (left: FrontlinePqcProcessVO, right: FrontlinePqcProcessVO) => {
  const sourceSort = resolvePqcProcessSourceSort(left) - resolvePqcProcessSourceSort(right)
  if (sourceSort !== 0) {
    return sourceSort
  }
  if (left.regulationSourceType === 'COMMON_PACKAGING') {
    const leftRank = resolveCommonPackagingProcessSort(left)
    const rightRank = resolveCommonPackagingProcessSort(right)
    return leftRank - rightRank ||
      (leftRank === 3 ? left.qaProcessSort - right.qaProcessSort : 0) ||
      left.qaProcessId - right.qaProcessId
  }
  return left.qaProcessSort - right.qaProcessSort || left.qaProcessId - right.qaProcessId
}

export const projectFrontlinePqcProcesses = (
  processes: FrontlinePqcProcessResponseVO[]
): FrontlinePqcProcessVO[] => {
  const orderedProcesses = processes
    .map<FrontlinePqcProcessVO>((process) => ({
      ...process,
      qaProcessName: process.regulationSourceType === 'COMMON_PACKAGING'
        ? commonPqcDisplayName(process.qaProcessName) : process.qaProcessName,
      pqcTaskOptions: process.pqcTaskOptions.map(normalizePqcTaskOption).sort(comparePqcTaskOptions)
    }))
    .sort(comparePqcProcesses)
  let nextCommonPackagingSort = Math.max(
    0,
    ...orderedProcesses
      .filter((process) => process.regulationSourceType !== 'COMMON_PACKAGING')
      .map((process) => process.qaProcessSort)
  )
  return orderedProcesses.map((process) =>
    process.regulationSourceType === 'COMMON_PACKAGING'
      ? { ...process, qaProcessSort: ++nextCommonPackagingSort }
      : process
  )
}
