const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const moduleRoot = path.resolve(__dirname, '../../..')
const read = (relativePath) => fs.readFileSync(path.resolve(moduleRoot, relativePath), 'utf8')
const sliceBetween = (source, start, end) => {
  const startIndex = source.indexOf(start)
  assert.ok(startIndex >= 0, `Cannot find start anchor: ${start}`)
  const endIndex = source.indexOf(end, startIndex + start.length)
  assert.ok(endIndex > startIndex, `Cannot find end anchor after: ${start}`)
  return source.slice(startIndex, endIndex)
}

const activeOrderService = read(
  'src/main/java/cn/iocoder/yudao/module/mes/service/pro/processpool/team/MesTeamLeaderActiveOrderServiceImpl.java'
)
const completionProgressPort = read(
  'src/main/java/cn/iocoder/yudao/module/mes/service/pro/processpool/team/MesTeamLeaderActiveOrderCompletionProgressPortImpl.java'
)
const orderProcessCompletionService = read(
  'src/main/java/cn/iocoder/yudao/module/mes/service/pro/processpool/team/MesTeamLeaderOrderProcessCompletionService.java'
)
const outputMaterialCalculator = read(
  'src/main/java/cn/iocoder/yudao/module/mes/service/pro/processpool/team/MesOutputMaterialProgressCalculator.java'
)
const eventMapper = read(
  'src/main/java/cn/iocoder/yudao/module/mes/dal/mysql/pro/processpool/MesProProcessPoolEventMapper.java'
)
const routeCandidateConfigService = read(
  'src/main/java/cn/iocoder/yudao/module/mes/service/pro/route/MesProRouteCandidateConfigServiceImpl.java'
)

const snapshotBuilderBlock = sliceBetween(
  activeOrderService,
  'private ProductionProcessConfigSnapshot resolveProductionProcessConfigSnapshot',
  'private JSONObject requireRouteProductionProcessConfig'
)
assert(
  snapshotBuilderBlock.includes('requireMaterialIds(activeOrder, routeMaterials.getJSONArray("inputMaterialIds"))') &&
    snapshotBuilderBlock.includes('requireMaterialIds(activeOrder, routeMaterials.getJSONArray("outputMaterialIds"))') &&
    snapshotBuilderBlock.includes('snapshot.put("outputMaterialIds", JSON.parseArray(outputMaterialIdsJson))') &&
    snapshotBuilderBlock.includes('JSON.toJSONString(snapshot)'),
  'Active-order production config snapshot must write frozen input/output material IDs from batchUseConfigs.'
)

const routeConfigBlock = sliceBetween(
  activeOrderService,
  'private JSONObject requireRouteProductionProcessConfig',
  'private JSONObject requireRouteMaterialConfig'
)
assert(
  routeConfigBlock.includes('config.getJSONArray("parameterRules") == null') &&
    !routeConfigBlock.includes('config.getJSONArray("outputMaterialIds") == null'),
  'Active-order production config validation must not require duplicated material IDs.'
)

const routeValidationBlock = sliceBetween(
  routeCandidateConfigService,
  'public static void validateProductionProcessConfigs',
  'private static void validateDeviceConfiguration'
)
assert(
  routeValidationBlock.includes('validateDeviceConfiguration(routeVersionId, config)') &&
    !routeValidationBlock.includes('config.getJSONArray("outputMaterialIds")'),
  'Route production config validation must remain independent from duplicated material IDs.'
)

assert(
  outputMaterialCalculator.includes('final class MesOutputMaterialProgressCalculator') &&
    outputMaterialCalculator.includes('calculateConservativeProcessProgress') &&
    outputMaterialCalculator.includes('parseOutputScope(activeOrder, snapshot)') &&
    outputMaterialCalculator.includes('config.getJSONArray("outputMaterialIds")') &&
    outputMaterialCalculator.includes('if (rawIds == null)') &&
    outputMaterialCalculator.includes('PRODUCTION_OUTPUT_MATERIAL_IDS_REQUIRED') &&
    outputMaterialCalculator.includes('currentAllocationQuantityByEventId') &&
    outputMaterialCalculator.includes('allocatedQuantity.compareTo(poolQuantity) > 0') &&
    /outputQuantity\.multiply\(allocatedQuantity\)\s*\.divide\(poolQuantity,/.test(outputMaterialCalculator) &&
    outputMaterialCalculator.includes('matchedEventIds.containsAll(currentAllocationQuantityByEventId.keySet())') &&
    !outputMaterialCalculator.includes('return allocationProgress == null ? BigDecimal.ZERO : allocationProgress'),
  'Shared output-material progress calculator must fail fast on missing outputMaterialIds, prorate event materialDetails by formal allocation quantity, and must not fall back to allocation progress.'
)

assert(
  eventMapper.includes('selectProductionSubmitsByWorkOrderIdsAndRouteIds') &&
    eventMapper.includes('in(MesProProcessPoolEventDO::getWorkOrderId, workOrderIds)') &&
    eventMapper.includes('in(MesProProcessPoolEventDO::getRouteId, routeIds)'),
  'Production event mapper must support bulk list-progress reads by work order and route.'
)

const listProgressBlock = sliceBetween(
  activeOrderService,
  'private Map<Long, ActiveOrderProgress> loadActiveOrderProgress',
  'private BigDecimal requireAllocationQuantity'
)
assert(
  listProgressBlock.includes('resolveConservativeProcessProgressQuantities') &&
    listProgressBlock.includes('progressQuantityByProcess'),
  'Active-order list progress and remaining quantities must use the same conservative output-material quantity.'
)

assert(
  completionProgressPort.includes('MesProProcessPoolEventMapper') &&
    completionProgressPort.includes('eventMapper.selectProductionSubmitsByIdsForUpdate') &&
    completionProgressPort.includes('MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress'),
  'Completion gate progress port must calculate production completion from frozen output materials and locked production events.'
)

assert(
  orderProcessCompletionService.includes('MesProcessPoolActiveOrderProcessSnapshotMapper') &&
    orderProcessCompletionService.includes('MesProProcessPoolEventMapper') &&
    !orderProcessCompletionService.includes('eventMapper.selectProductionSubmitsByWorkOrderAndRouteForUpdate') &&
    orderProcessCompletionService.includes('eventMapper.selectProductionSubmitsByIdsForUpdate(sourceEventIds)') &&
    orderProcessCompletionService.includes('MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress'),
  'Order process completion records must use the same conservative output-material completion quantity as the release gate.'
)

console.log('PASS: EDHR-STATIC-013 output-material snapshot and progress contract')
