import type { TeamLeaderActiveOrderInputMaterialDetailRespVO } from '@/api/mes/pro/processpool/teamLeader'

export const hasFormalInputMaterialEvidence = (
  material: TeamLeaderActiveOrderInputMaterialDetailRespVO
) => Boolean(material.sourcePickListItemIds?.length)

export const inputMaterialEvidenceKey = (
  material: TeamLeaderActiveOrderInputMaterialDetailRespVO
) => [
  material.materialCode,
  [...(material.sourcePickListIds ?? [])].map(String).sort().join('|'),
  [...(material.sourcePickListItemIds ?? [])].map(String).sort().join('|')
].join('::')

export const formatInputMaterialSource = (
  material: TeamLeaderActiveOrderInputMaterialDetailRespVO
) => {
  if (material.replacements) {
    if (material.sourceMatchWarning) return material.sourceMatchWarning
    return hasFormalInputMaterialEvidence(material) ? '本订单正式领料（工序物料替换）' : '待完工回填'
  }
  const sources: string[] = []
  if (hasFormalInputMaterialEvidence(material)) sources.push('本订单正式领料（同编码关联）')
  if (material.routeOutputProcessNames?.length) {
    sources.push(`路线配置产出工序 ${material.routeOutputProcessNames.join('、')}`)
  }
  if (sources.length) return sources.join('。')
  return material.sourceMatchWarning || '路线输入配置，尚未关联正式领料明细'
}
