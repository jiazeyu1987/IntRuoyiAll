import { toChineseErrorMessage } from '@/utils/errorMessage'
import { ProFeedbackApi } from '@/api/mes/pro/feedback'
import type {
  FrontlineActiveOrderVO,
  FrontlineDeviceRouteProcessVO,
  FrontlineEmployeeCandidateVO,
  FrontlinePqcProcessVO,
  FrontlinePqcSwitchActualEmployeeReqVO,
  FrontlinePqcSwitchActualEmployeeRespVO,
  FrontlinePqcTemplateVO,
  FrontlineRuntimeConfigVO,
  FrontlineRuntimeEmployeeVO,
  FrontlineSwitchActualEmployeeReqVO,
  FrontlineSwitchActualEmployeeRespVO,
  FrontlineTemplateVO
} from '@/api/mes/pro/feedback'

export const FRONTLINE_PQC_NO_PENDING_ORDER_TEXT = '当前暂无待执行 PQC 检验任务'

export class FrontlinePqcStaleActiveOrderSelectionError extends Error {
  constructor() {
    super('PQC活跃订单选择已被更新请求替代')
    this.name = 'FrontlinePqcStaleActiveOrderSelectionError'
  }
}

export class FrontlineProductionStaleActiveOrderSelectionError extends Error {
  constructor() {
    super('生产订单选择已被更新请求替代')
    this.name = 'FrontlineProductionStaleActiveOrderSelectionError'
  }
}

interface FrontlineProductionRuntimeCacheEntry {
  runtimeConfig: FrontlineRuntimeConfigVO
  employeeOptions: FrontlineEmployeeCandidateVO[]
}

interface FrontlineEmployeeSwitchCacheEntry {
  result: FrontlineSwitchActualEmployeeRespVO
}

interface FrontlineProductionRuntimeCache {
  runtimeConfigByProcessKey: Record<string, FrontlineProductionRuntimeCacheEntry>
  employeeSwitchByKey: Record<string, FrontlineEmployeeSwitchCacheEntry>
}

export interface FrontlineDeviceEmployeeState {
  activeOrderOptions: FrontlineActiveOrderVO[]
  productionActiveOrdersLoaded: boolean
  productionProcessOptions: FrontlineDeviceRouteProcessVO[]
  processOptions: Array<FrontlineDeviceRouteProcessVO | FrontlinePqcProcessVO>
  employeeOptions: FrontlineEmployeeCandidateVO[]
  selectedActiveOrder?: FrontlineActiveOrderVO
  selectedProcess?: FrontlineDeviceRouteProcessVO | FrontlinePqcProcessVO
  selectedEmployee?: FrontlineEmployeeCandidateVO
  runtimeConfig?: FrontlineRuntimeConfigVO
  latestInternalReportingSetting?: { enabled: boolean }
  template?: FrontlineTemplateVO | FrontlinePqcTemplateVO
  loadingActiveOrders: boolean
  loadingProcesses: boolean
  loadingEmployees: boolean
  loadingTemplate: boolean
  preloadingRuntimeCache: boolean
  productionRuntimeCache: FrontlineProductionRuntimeCache
  pqcProcessOptionsCache: Map<string, FrontlinePqcProcessVO[]>
  pqcProcessOptionsRequests: Map<string, Promise<FrontlinePqcProcessVO[]>>
  pqcProcessCacheInvalidationVersionByOrder: Record<string, number>
  pqcEmployeeOptionsCache?: FrontlineEmployeeCandidateVO[]
  pqcEmployeeOptionsRequest?: Promise<FrontlineEmployeeCandidateVO[]>
  productionActiveOrderSelectionRequestToken: number
  pqcActiveOrderSelectionRequestToken: number
  processSelectionRequestToken: number
  employeeSwitchRequestToken: number
  lastError?: string
}

const frontlinePqcActiveOrderRequests = new WeakMap<
  FrontlineDeviceEmployeeState,
  { selectionToken: number; orderId?: number; promise: Promise<FrontlineActiveOrderVO[]> }
>()

export const createFrontlineDeviceEmployeeState = (): FrontlineDeviceEmployeeState => ({
  activeOrderOptions: [],
  productionActiveOrdersLoaded: false,
  productionProcessOptions: [],
  processOptions: [],
  employeeOptions: [],
  loadingActiveOrders: false,
  loadingProcesses: false,
  loadingEmployees: false,
  loadingTemplate: false,
  preloadingRuntimeCache: false,
  productionRuntimeCache: {
    runtimeConfigByProcessKey: {},
    employeeSwitchByKey: {}
  },
  pqcProcessOptionsCache: new Map<string, FrontlinePqcProcessVO[]>(),
  pqcProcessOptionsRequests: new Map<string, Promise<FrontlinePqcProcessVO[]>>(),
  pqcProcessCacheInvalidationVersionByOrder: {},
  productionActiveOrderSelectionRequestToken: 0,
  pqcActiveOrderSelectionRequestToken: 0,
  processSelectionRequestToken: 0,
  employeeSwitchRequestToken: 0
})

export const buildFrontlineEmployeeSwitchPayload = (
  process: FrontlineDeviceRouteProcessVO | undefined,
  actualEmployeeId: number | undefined,
  identityDomain: FrontlineSwitchActualEmployeeReqVO['identityDomain']
): FrontlineSwitchActualEmployeeReqVO => {
  if (!process) {
    throw new Error('当前工序不能为空')
  }
  if (!actualEmployeeId) {
    throw new Error('实际填写员工不能为空')
  }
  if (!process.activeOrderId) {
    throw new Error('当前工序缺少活跃订单身份，无法切换员工')
  }
  return {
    activeOrderId: process.activeOrderId,
    routeId: process.routeId,
    routeProcessId: process.routeProcessId,
    processId: process.processId,
    actualEmployeeId,
    identityDomain
  }
}

export const buildFrontlinePqcEmployeeSwitchPayload = (
  activeOrder: FrontlineActiveOrderVO | undefined,
  process: FrontlinePqcProcessVO | undefined,
  taskOption: FrontlinePqcProcessVO['pqcTaskOptions'][number] | undefined,
  actualEmployeeId: number | undefined
): FrontlinePqcSwitchActualEmployeeReqVO => {
  if (!activeOrder) {
    throw new Error('当前活跃订单不能为空')
  }
  if (!process) {
    throw new Error('当前工序不能为空')
  }
  if (!actualEmployeeId) {
    throw new Error('实际填写员工不能为空')
  }
  if (!taskOption) {
    throw new Error('当前PQC任务不能为空')
  }
  return {
    activeOrderId: activeOrder.activeOrderId,
    regulationVersionId: taskOption.regulationVersionId,
    qaProcessId: taskOption.qaProcessId,
    pqcTaskId: taskOption.pqcTaskId,
    actualEmployeeId
  }
}

export const buildFrontlinePqcActiveOrderProcessCacheKey = (
  activeOrder: FrontlineActiveOrderVO,
  actualEmployeeId?: number
) => `${activeOrder.activeOrderId}:${actualEmployeeId || 'unknown'}`

export const buildFrontlineActiveOrderPickerKey = (activeOrder: FrontlineActiveOrderVO) =>
  String(activeOrder.activeOrderId)

export const isSameFrontlineActiveOrder = (
  left?: FrontlineActiveOrderVO,
  right?: FrontlineActiveOrderVO
) => Boolean(left && right && left.activeOrderId === right.activeOrderId)

export const loadFrontlineDeviceProcesses = async (state: FrontlineDeviceEmployeeState) => {
  state.loadingProcesses = true
  state.lastError = undefined
  try {
    const processes = await ProFeedbackApi.getFrontlineDeviceAccountProcesses()
    state.productionProcessOptions = processes
    state.processOptions = state.selectedActiveOrder
      ? processes.filter((process) => process.routeId === state.selectedActiveOrder?.routeId)
      : []
    retainFrontlineRuntimeCacheForProcesses(state, processes)
    return processes
  } catch (error) {
    state.lastError = resolveFrontlineErrorMessage(error)
    throw error
  } finally {
    state.loadingProcesses = false
  }
}

export const loadFrontlinePqcActiveOrders = async (state: FrontlineDeviceEmployeeState, isCurrent: () => boolean = () => true) => {
  state.loadingActiveOrders = true
  state.lastError = undefined
  const selectionToken = state.pqcActiveOrderSelectionRequestToken
  const orderId = state.selectedActiveOrder?.activeOrderId
  const sameSelection = () => isCurrent() && state.pqcActiveOrderSelectionRequestToken === selectionToken &&
    state.selectedActiveOrder?.activeOrderId === orderId
  let request = frontlinePqcActiveOrderRequests.get(state)
  try {
    if (!request || request.selectionToken !== selectionToken || request.orderId !== orderId) {
      request = { selectionToken, orderId, promise: ProFeedbackApi.getFrontlinePqcActiveOrders() }
      frontlinePqcActiveOrderRequests.set(state, request)
    }
    const activeOrders = await request.promise
    if (!sameSelection()) return activeOrders
    state.activeOrderOptions = activeOrders
    pruneFrontlinePqcProcessCache(state, activeOrders)
    clearFrontlinePqcSelectionIfUnavailable(state, activeOrders)
    return activeOrders
  } catch (error) {
    if (sameSelection()) state.lastError = resolveFrontlineErrorMessage(error)
    throw error
  } finally {
    if (frontlinePqcActiveOrderRequests.get(state) === request) {
      frontlinePqcActiveOrderRequests.delete(state)
      state.loadingActiveOrders = false
    }
  }
}

export const applyFrontlineProductionActiveOrders = (
  state: FrontlineDeviceEmployeeState,
  activeOrders: FrontlineActiveOrderVO[]
) => {
  state.activeOrderOptions = activeOrders
  state.productionActiveOrdersLoaded = true
  state.lastError = undefined
  if (!state.selectedActiveOrder || activeOrders.some(order =>
    !order.readBlocked && isSameFrontlineActiveOrder(order, state.selectedActiveOrder)
  )) return
  state.selectedActiveOrder = undefined
  state.selectedProcess = undefined
  state.selectedEmployee = undefined
  state.runtimeConfig = undefined
  state.template = undefined
  state.productionProcessOptions = []
  state.processOptions = []
  state.employeeOptions = []
}

export const loadFrontlineProductionActiveOrders = async (state: FrontlineDeviceEmployeeState, isCurrent: () => boolean = () => true) => {
  state.loadingActiveOrders = true
  state.lastError = undefined
  try {
    const activeOrders = await ProFeedbackApi.getFrontlineProductionActiveOrders()
    if (!isCurrent()) return activeOrders
    applyFrontlineProductionActiveOrders(state, activeOrders)
    return activeOrders
  } catch (error) {
    if (isCurrent()) state.lastError = resolveFrontlineErrorMessage(error)
    throw error
  } finally {
    if (isCurrent()) state.loadingActiveOrders = false
  }
}

export const clearFrontlinePqcSelectionIfUnavailable = (
  state: FrontlineDeviceEmployeeState,
  activeOrders: FrontlineActiveOrderVO[]
) => {
  if (!state.selectedActiveOrder) {
    return
  }
  const selectedActiveOrder = state.selectedActiveOrder
  const stillAvailable = activeOrders.some((activeOrder) =>
    !activeOrder.readBlocked && activeOrder.activeOrderId === selectedActiveOrder.activeOrderId
  )
  if (stillAvailable) {
    return
  }
  state.pqcActiveOrderSelectionRequestToken += 1
  state.processSelectionRequestToken += 1
  state.employeeSwitchRequestToken += 1
  state.loadingProcesses = false
  state.loadingEmployees = false
  state.loadingTemplate = false
  state.lastError = '当前订单已不可用，请重新选择订单。'
  state.selectedActiveOrder = undefined
  state.selectedProcess = undefined
  state.selectedEmployee = undefined
  state.runtimeConfig = undefined
  state.template = undefined
  state.processOptions = []
  state.employeeOptions = []
}

const pruneFrontlinePqcProcessCache = (
  state: FrontlineDeviceEmployeeState,
  activeOrders: FrontlineActiveOrderVO[]
) => {
  const activeOrderIds = new Set(activeOrders.filter((order) => !order.readBlocked)
    .map((activeOrder) => String(activeOrder.activeOrderId)))
  for (const cacheKey of state.pqcProcessOptionsCache.keys()) {
    if (!activeOrderIds.has(cacheKey.split(':')[0])) {
      state.pqcProcessOptionsCache.delete(cacheKey)
    }
  }
  for (const key of state.pqcProcessOptionsRequests.keys()) {
    if (!activeOrderIds.has(key.split(':')[0])) state.pqcProcessOptionsRequests.delete(key)
  }
  for (const activeOrderId of Object.keys(state.pqcProcessCacheInvalidationVersionByOrder)) {
    if (!activeOrderIds.has(activeOrderId)) {
      delete state.pqcProcessCacheInvalidationVersionByOrder[activeOrderId]
    }
  }
}

export const invalidateFrontlinePqcProcessCacheForActiveOrder = (
  state: FrontlineDeviceEmployeeState,
  activeOrderId: number
) => {
  const activeOrderKey = String(activeOrderId)
  state.pqcProcessCacheInvalidationVersionByOrder[activeOrderKey] =
    (state.pqcProcessCacheInvalidationVersionByOrder[activeOrderKey] || 0) + 1
  for (const cacheKey of state.pqcProcessOptionsCache.keys()) {
    if (cacheKey.split(':')[0] === activeOrderKey) {
      state.pqcProcessOptionsCache.delete(cacheKey)
    }
  }
  for (const requestKey of state.pqcProcessOptionsRequests.keys()) {
    if (requestKey.split(':')[0] === activeOrderKey) {
      state.pqcProcessOptionsRequests.delete(requestKey)
    }
  }
}

const getPqcProcessesWithCache = async (
  state: FrontlineDeviceEmployeeState,
  activeOrder: FrontlineActiveOrderVO,
  actualEmployeeId?: number
) => {
  const cacheKey = buildFrontlinePqcActiveOrderProcessCacheKey(activeOrder, actualEmployeeId)
  const activeOrderKey = String(activeOrder.activeOrderId)
  const cacheVersion = state.pqcProcessCacheInvalidationVersionByOrder[activeOrderKey] || 0
  const cachedProcesses = state.pqcProcessOptionsCache.get(cacheKey)
  if (cachedProcesses) {
    return cachedProcesses
  }
  const existingRequest = state.pqcProcessOptionsRequests.get(cacheKey)
  if (existingRequest) {
    return await existingRequest
  }
  const request: Promise<FrontlinePqcProcessVO[]> = ProFeedbackApi.getPqcProcesses(activeOrder.activeOrderId, actualEmployeeId).then((processes) => {
    // 旧周期移出订单池后，版本号也会被清理。只允许仍登记在该键上的请求回填。
    if (state.pqcProcessOptionsRequests.get(cacheKey) !== request) return processes
    if ((state.pqcProcessCacheInvalidationVersionByOrder[activeOrderKey] || 0) === cacheVersion) {
      state.pqcProcessOptionsCache.set(cacheKey, processes)
    }
    return processes
  })
  state.pqcProcessOptionsRequests.set(cacheKey, request)
  try {
    return await request
  } finally {
    if (state.pqcProcessOptionsRequests.get(cacheKey) === request) {
      state.pqcProcessOptionsRequests.delete(cacheKey)
    }
  }
}

const getFrontlinePqcEmployeeCandidatesWithCache = async (
  state: FrontlineDeviceEmployeeState
) => {
  if (state.pqcEmployeeOptionsCache) {
    return state.pqcEmployeeOptionsCache
  }
  if (state.pqcEmployeeOptionsRequest) {
    return await state.pqcEmployeeOptionsRequest
  }
  const request = ProFeedbackApi.getFrontlinePqcEmployeeCandidates().then((employees) => {
    state.pqcEmployeeOptionsCache = employees
    return employees
  })
  state.pqcEmployeeOptionsRequest = request
  try {
    return await request
  } finally {
    if (state.pqcEmployeeOptionsRequest === request) {
      state.pqcEmployeeOptionsRequest = undefined
    }
  }
}

export const preloadFrontlinePqcSwitchingCache = async (
  state: FrontlineDeviceEmployeeState
) => {
  state.lastError = undefined
  try {
    await Promise.all([
      loadFrontlinePqcActiveOrders(state),
      getFrontlinePqcEmployeeCandidatesWithCache(state)
    ])
  } catch (error) {
    state.lastError = resolveFrontlineErrorMessage(error)
    throw error
  }
}

export const selectFrontlineProductionActiveOrder = async (
  state: FrontlineDeviceEmployeeState,
  activeOrder: FrontlineActiveOrderVO
) => {
  if (activeOrder.readBlocked) {
    const error = new Error(activeOrder.readBlockReason || '订单数据异常，暂不可填写')
    state.lastError = error.message
    throw error
  }
  const requestToken = ++state.productionActiveOrderSelectionRequestToken
  state.processSelectionRequestToken += 1
  state.employeeSwitchRequestToken += 1
  state.loadingEmployees = false
  state.loadingTemplate = false
  state.selectedActiveOrder = activeOrder
  state.selectedProcess = undefined
  state.selectedEmployee = undefined
  state.runtimeConfig = undefined
  state.template = undefined
  state.productionProcessOptions = []
  state.processOptions = []
  state.employeeOptions = []
  state.loadingProcesses = false
  state.lastError = undefined

  const orderLabel = activeOrder.workOrderCode || String(activeOrder.workOrderId)
  if (!activeOrder.routeId) {
    const error = new Error('生产订单 ' + orderLabel + ' 缺少正式工艺路线。')
    state.lastError = error.message
    throw error
  }
  state.loadingProcesses = true
  try {
    const processes = await ProFeedbackApi.getFrontlineProductionActiveOrderProcesses(
      activeOrder.activeOrderId
    )
    if (state.productionActiveOrderSelectionRequestToken !== requestToken) {
      throw new FrontlineProductionStaleActiveOrderSelectionError()
    }
    state.productionProcessOptions = processes
    retainFrontlineRuntimeCacheForProcesses(state, processes)
    const routeProcesses = processes
    if (routeProcesses.some((process) => process.activeOrderId !== activeOrder.activeOrderId)) {
      throw new Error('生产订单 ' + orderLabel + ' 的冻结工序身份与所选活跃订单不一致。')
    }
    if (routeProcesses.length === 0) {
      throw new Error('生产订单 ' + orderLabel + ' 的正式工艺路线没有可用工序。')
    }
    state.processOptions = routeProcesses
    return routeProcesses
  } catch (error) {
    if (state.productionActiveOrderSelectionRequestToken !== requestToken) {
      throw new FrontlineProductionStaleActiveOrderSelectionError()
    }
    state.lastError = resolveFrontlineErrorMessage(error)
    throw error
  } finally {
    if (state.productionActiveOrderSelectionRequestToken === requestToken) {
      state.loadingProcesses = false
    }
  }
}

export const selectFrontlinePqcActiveOrder = async (
  state: FrontlineDeviceEmployeeState,
  activeOrder: FrontlineActiveOrderVO,
  actualEmployeeId?: number
) => {
  if (activeOrder.readBlocked) {
    const error = new Error(activeOrder.readBlockReason)
    state.lastError = error.message
    throw error
  }
  const requestToken = ++state.pqcActiveOrderSelectionRequestToken
  state.processSelectionRequestToken += 1
  state.employeeSwitchRequestToken += 1
  state.runtimeConfig = undefined
  invalidateFrontlinePqcProcessCacheForActiveOrder(state, activeOrder.activeOrderId)
  const cacheKey = buildFrontlinePqcActiveOrderProcessCacheKey(activeOrder, actualEmployeeId)
  const cachedProcesses = state.pqcProcessOptionsCache.get(cacheKey)
  state.selectedActiveOrder = activeOrder
  state.selectedProcess = undefined
  state.selectedEmployee = undefined
  state.template = undefined
  state.employeeOptions = []
  if (cachedProcesses) {
    state.processOptions = cachedProcesses
    state.loadingProcesses = false
    state.lastError = undefined
    return cachedProcesses
  }
  state.processOptions = []
  state.loadingProcesses = true
  state.lastError = undefined
  try {
    const processes = await getPqcProcessesWithCache(state, activeOrder, actualEmployeeId)
    if (state.pqcActiveOrderSelectionRequestToken !== requestToken) {
      throw new FrontlinePqcStaleActiveOrderSelectionError()
    }
    state.processOptions = processes
    return processes
  } catch (error) {
    if (state.pqcActiveOrderSelectionRequestToken !== requestToken) {
      throw new FrontlinePqcStaleActiveOrderSelectionError()
    }
    state.lastError = resolveFrontlineErrorMessage(error)
    throw error
  } finally {
    if (state.pqcActiveOrderSelectionRequestToken === requestToken) {
      state.loadingProcesses = false
    }
  }
}

export const selectFrontlineProcess = async (
  state: FrontlineDeviceEmployeeState,
  process: FrontlineDeviceRouteProcessVO
) => {
  if (!process.activeOrderId) {
    const error = new Error('当前工序缺少活跃订单身份，无法加载运行配置')
    state.lastError = error.message
    throw error
  }
  const requestToken = ++state.processSelectionRequestToken
  // 连续切换时，上一工序尚未完成的员工请求不能再写入当前表单。
  ++state.employeeSwitchRequestToken
  state.loadingTemplate = false
  state.loadingEmployees = false
  state.selectedProcess = process
  state.selectedEmployee = undefined
  state.template = undefined
  state.runtimeConfig = undefined
  state.employeeOptions = []
  state.lastError = undefined

  const cachedRuntimeConfig = readFrontlineRuntimeConfigCache(state, process)
  if (cachedRuntimeConfig) {
    return applyFrontlineRuntimeConfig(state, process, cachedRuntimeConfig.runtimeConfig)
  }

  state.loadingEmployees = true
  try {
    const runtimeConfig = await ensureFrontlineRuntimeConfig(state, process)
    if (state.processSelectionRequestToken !== requestToken) {
      return state.employeeOptions
    }
    return applyFrontlineRuntimeConfig(state, process, runtimeConfig)
  } catch (error) {
    if (state.processSelectionRequestToken !== requestToken) {
      return state.employeeOptions
    }
    state.lastError = resolveFrontlineErrorMessage(error)
    throw error
  } finally {
    if (state.processSelectionRequestToken === requestToken) {
      state.loadingEmployees = false
    }
  }
}

const toEmployeeCandidate = (employee: FrontlineRuntimeEmployeeVO): FrontlineEmployeeCandidateVO => ({
  userId: employee.systemUserId || employee.employeeProfileId,
  username: employee.employeeCode,
  nickname: employee.displayName || employee.employeeName,
  employeeProfileId: employee.employeeProfileId,
  systemUserId: employee.systemUserId,
  employeeCode: employee.employeeCode,
  employeeName: employee.displayName || employee.employeeName,
  displayName: employee.displayName,
  employeeType: employee.employeeType
})

export const selectFrontlinePqcProcess = async (
  state: FrontlineDeviceEmployeeState,
  process: FrontlinePqcProcessVO
) => {
  const requestToken = ++state.processSelectionRequestToken
  const isCurrent = () => requestToken === state.processSelectionRequestToken
  const cachedEmployees = state.pqcEmployeeOptionsCache
  state.selectedProcess = process
  state.selectedEmployee = undefined
  state.template = undefined
  if (cachedEmployees) {
    state.employeeOptions = cachedEmployees
    state.loadingEmployees = false
    state.lastError = undefined
    return cachedEmployees
  }
  state.employeeOptions = []
  state.loadingEmployees = true
  state.lastError = undefined
  try {
    const employees = await getFrontlinePqcEmployeeCandidatesWithCache(state)
    if (!isCurrent()) return []
    state.employeeOptions = employees
    return employees
  } catch (error) {
    if (isCurrent()) state.lastError = resolveFrontlineErrorMessage(error)
    throw error
  } finally {
    if (isCurrent()) state.loadingEmployees = false
  }
}

export const switchFrontlineActualEmployee = async (
  state: FrontlineDeviceEmployeeState,
  actualEmployeeId: number,
  identityDomain: FrontlineSwitchActualEmployeeReqVO['identityDomain']
): Promise<FrontlineSwitchActualEmployeeRespVO> => {
  const selectedProcess = state.selectedProcess
  if (!selectedProcess || !('routeProcessId' in selectedProcess)) {
    throw new Error('当前生产工序不能为空')
  }
  const payload = buildFrontlineEmployeeSwitchPayload(selectedProcess, actualEmployeeId, identityDomain)
  const requestToken = ++state.employeeSwitchRequestToken
  const cachedSwitch = readFrontlineEmployeeSwitchCache(state, payload)
  if (cachedSwitch) {
    state.loadingTemplate = false
    return applyFrontlineEmployeeSwitchResult(state, cachedSwitch.result)
  }

  state.template = undefined
  state.loadingTemplate = true
  state.lastError = undefined
  try {
    const result = await ProFeedbackApi.switchFrontlineActualEmployee(payload)
    if (state.employeeSwitchRequestToken !== requestToken) {
      return result
    }
    cacheFrontlineEmployeeSwitchResult(state, payload, result)
    return applyFrontlineEmployeeSwitchResult(state, result)
  } catch (error) {
    if (state.employeeSwitchRequestToken !== requestToken) {
      throw error
    }
    state.lastError = resolveFrontlineErrorMessage(error)
    throw error
  } finally {
    if (state.employeeSwitchRequestToken === requestToken) {
      state.loadingTemplate = false
    }
  }
}

export const switchFrontlinePqcActualEmployee = async (
  state: FrontlineDeviceEmployeeState,
  taskOption: FrontlinePqcProcessVO['pqcTaskOptions'][number] | undefined,
  actualEmployeeId: number
): Promise<FrontlinePqcSwitchActualEmployeeRespVO> => {
  const payload = buildFrontlinePqcEmployeeSwitchPayload(
    state.selectedActiveOrder,
    state.selectedProcess as FrontlinePqcProcessVO | undefined,
    taskOption,
    actualEmployeeId
  )
  const requestToken = ++state.employeeSwitchRequestToken
  state.template = undefined
  state.loadingTemplate = true
  state.lastError = undefined
  console.info('[PQC签名诊断] 请求切换实际填写员工', payload)
  try {
    const result = await ProFeedbackApi.switchFrontlinePqcActualEmployee(payload)
    console.info('[PQC签名诊断] 实际填写员工切换成功', {
      request: payload,
      response: {
        actualEmployeeId: result.actualEmployeeId,
        routeId: result.routeId,
        regulationVersionId: result.regulationVersionId,
        qaProcessId: result.qaProcessId
      }
    })
    if (state.employeeSwitchRequestToken !== requestToken) {
      return result
    }
    state.selectedEmployee = state.employeeOptions.find((employee) => employee.userId === result.actualEmployeeId)
    state.template = result.template
    return result
  } catch (error) {
    console.error('[PQC签名诊断] 实际填写员工切换失败', {
      request: payload,
      message: resolveFrontlineErrorMessage(error)
    })
    if (state.employeeSwitchRequestToken !== requestToken) {
      throw error
    }
    state.lastError = resolveFrontlineErrorMessage(error)
    throw error
  } finally {
    if (state.employeeSwitchRequestToken === requestToken) {
      state.loadingTemplate = false
    }
  }
}

const resolveFrontlineErrorMessage = (error: unknown): string => {
  if (error instanceof Error) {
    return toChineseErrorMessage(error.message)
  }
  return toChineseErrorMessage(String(error))
}

const createFrontlineBaseProcessKey = (
  process: Pick<FrontlineDeviceRouteProcessVO, 'routeId' | 'routeProcessId' | 'processId'>
) => `${process.routeId}:${process.routeProcessId}:${process.processId}`

const requireFrontlineProcessActiveOrderId = (
  process: Pick<FrontlineDeviceRouteProcessVO, 'activeOrderId'>
) => {
  if (!process.activeOrderId) {
    throw new Error('当前工序缺少活跃订单身份，无法加载运行配置')
  }
  return process.activeOrderId
}

const createFrontlineProcessRuntimeCacheKey = (
  process: Pick<FrontlineDeviceRouteProcessVO, 'activeOrderId' | 'routeId' | 'routeProcessId' | 'processId'>
) => `${process.activeOrderId}:${createFrontlineBaseProcessKey(process)}`

const createFrontlineEmployeeSwitchCacheKey = (payload: FrontlineSwitchActualEmployeeReqVO) =>
  `${payload.activeOrderId}:${payload.routeId}:${payload.routeProcessId}:${payload.processId}:${payload.actualEmployeeId}:${payload.identityDomain}`

const readFrontlineRuntimeConfigCache = (
  state: FrontlineDeviceEmployeeState,
  process: FrontlineDeviceRouteProcessVO
) => state.productionRuntimeCache.runtimeConfigByProcessKey[
  createFrontlineProcessRuntimeCacheKey(process)
]

const cacheFrontlineRuntimeConfig = (
  state: FrontlineDeviceEmployeeState,
  process: FrontlineDeviceRouteProcessVO,
  runtimeConfig: FrontlineRuntimeConfigVO
) => {
  const activeOrderId = requireFrontlineProcessActiveOrderId(process)
  state.productionRuntimeCache.runtimeConfigByProcessKey[
    createFrontlineProcessRuntimeCacheKey(process)
  ] = {
    runtimeConfig,
    employeeOptions: runtimeConfig.employees.map(toEmployeeCandidate)
  }
  runtimeConfig.employeeSwitchSnapshots.forEach((snapshot) => {
    cacheFrontlineEmployeeSwitchResult(state, {
      activeOrderId,
      routeId: process.routeId,
      routeProcessId: process.routeProcessId,
      processId: process.processId,
      identityDomain: snapshot.identityDomain,
      actualEmployeeId: snapshot.actualEmployeeId
    }, snapshot)
  })
}

const applyFrontlineRuntimeConfig = (
  state: FrontlineDeviceEmployeeState,
  process: FrontlineDeviceRouteProcessVO,
  runtimeConfig: FrontlineRuntimeConfigVO
) => {
  const cacheEntry = readFrontlineRuntimeConfigCache(state, process)
  state.runtimeConfig = runtimeConfig
  state.employeeOptions = cacheEntry?.employeeOptions || runtimeConfig.employees.map(toEmployeeCandidate)
  return state.employeeOptions
}

const readFrontlineEmployeeSwitchCache = (
  state: FrontlineDeviceEmployeeState,
  payload: FrontlineSwitchActualEmployeeReqVO
) => state.productionRuntimeCache.employeeSwitchByKey[createFrontlineEmployeeSwitchCacheKey(payload)]

const cacheFrontlineEmployeeSwitchResult = (
  state: FrontlineDeviceEmployeeState,
  payload: FrontlineSwitchActualEmployeeReqVO,
  result: FrontlineSwitchActualEmployeeRespVO
) => {
  state.productionRuntimeCache.employeeSwitchByKey[createFrontlineEmployeeSwitchCacheKey(payload)] = {
    result
  }
}

const applyFrontlineEmployeeSwitchResult = (
  state: FrontlineDeviceEmployeeState,
  result: FrontlineSwitchActualEmployeeRespVO
) => {
  state.selectedEmployee = state.employeeOptions.find((employee) => employee.userId === result.actualEmployeeId
    && (employee.systemUserId ? 'SYSTEM_USER' : 'MES_EMPLOYEE_PROFILE') === result.identityDomain)
  state.template = result.template
  return result
}

const retainFrontlineRuntimeCacheForProcesses = (
  state: FrontlineDeviceEmployeeState,
  processes: FrontlineDeviceRouteProcessVO[]
) => {
  const allowedRuntimeKeys = new Set(processes.map((process) =>
    createFrontlineProcessRuntimeCacheKey(process)
  ))
  const allowedProcessKeys = new Set(processes.map((process) =>
    `${process.activeOrderId}:${createFrontlineBaseProcessKey(process)}`
  ))
  for (const key of Object.keys(state.productionRuntimeCache.runtimeConfigByProcessKey)) {
    if (!allowedRuntimeKeys.has(key)) {
      delete state.productionRuntimeCache.runtimeConfigByProcessKey[key]
    }
  }
  for (const key of Object.keys(state.productionRuntimeCache.employeeSwitchByKey)) {
    const processKey = key.split(':').slice(0, 4).join(':')
    if (!allowedProcessKeys.has(processKey)) {
      delete state.productionRuntimeCache.employeeSwitchByKey[key]
    }
  }
}

// 相邻预读、全屏预读和实际点击共用同一笔请求，仅选中工序的调用方可以更新表单。
const runtimeConfigRequests = new WeakMap<FrontlineDeviceEmployeeState, Map<string, Promise<FrontlineRuntimeConfigVO>>>()

export const ensureFrontlineRuntimeConfig = async (
  state: FrontlineDeviceEmployeeState,
  process: FrontlineDeviceRouteProcessVO
) => {
  const activeOrderId = requireFrontlineProcessActiveOrderId(process)
  const cached = readFrontlineRuntimeConfigCache(state, process)
  if (cached) return cached.runtimeConfig
  const orderToken = state.productionActiveOrderSelectionRequestToken
  const key = `${orderToken}:${createFrontlineProcessRuntimeCacheKey(process)}`
  let requests = runtimeConfigRequests.get(state)
  if (!requests) {
    requests = new Map()
    runtimeConfigRequests.set(state, requests)
  }
  const pending = requests.get(key)
  if (pending) return pending
  const request = ProFeedbackApi.getFrontlineRuntimeConfig({
    activeOrderId,
    routeId: process.routeId,
    routeProcessId: process.routeProcessId,
    processId: process.processId
  }).then(config => {
    if (state.productionActiveOrderSelectionRequestToken === orderToken) {
      cacheFrontlineRuntimeConfig(state, process, config)
      // 只有本次订单的新响应能更新租户设置，切回缓存工序时保留最新状态。
      state.latestInternalReportingSetting = { enabled: config.internalReportingEnabled === true }
    }
    return config
  })
  requests.set(key, request)
  try {
    return await request
  } finally {
    requests.delete(key)
  }
}

export const preloadFrontlineProductionRuntimeCache = async (
  state: FrontlineDeviceEmployeeState,
  processes: FrontlineDeviceRouteProcessVO[] = state.processOptions.filter(
    (process): process is FrontlineDeviceRouteProcessVO => 'routeProcessId' in process
  )
) => {
  const uniqueProcesses = processes.filter((process, index, items) =>
    items.findIndex((item) =>
      createFrontlineProcessRuntimeCacheKey(item) === createFrontlineProcessRuntimeCacheKey(process)
    ) === index
  )
  if (uniqueProcesses.some((process) => !process.activeOrderId)) {
    const error = new Error('当前工序缺少活跃订单身份，无法预加载运行配置')
    state.lastError = error.message
    throw error
  }
  const uncachedProcesses = uniqueProcesses.filter((process) =>
    !readFrontlineRuntimeConfigCache(state, process)
  )
  if (uncachedProcesses.length === 0) {
    return
  }

  state.preloadingRuntimeCache = true
  state.lastError = undefined
  try {
    await Promise.all(uncachedProcesses.map(process => ensureFrontlineRuntimeConfig(state, process)))
  } catch (error) {
    state.lastError = resolveFrontlineErrorMessage(error)
    throw error
  } finally {
    state.preloadingRuntimeCache = false
  }
}
