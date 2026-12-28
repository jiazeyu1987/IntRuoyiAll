// 预览和历史回执共用同一套文案。原始说明含追溯信息，只读不改，不用于判定能否完工。
type CompletionException = { code: string; message: string }

function withProcess(name: string | undefined, reason: string) {
  // “组装Ⅰ工序”和“组装Ⅱ工序”是不同工序，名称中的罗马数字属于正式名称。
  const label = name?.replace(/编码|编号|[^\p{Script=Han}Ⅰ-Ⅻ]/gu, '')
  return label ? `${label}：${reason}` : reason
}

export function formatCompletionException({ code, message }: CompletionException): string {
  switch (code) {
    case 'ROUTE_CHANGED':
      return message.includes('启用路线ID：无')
        ? '当前没有启用的工艺路线，请核对生产时使用的路线。'
        : '生产时使用的工艺路线与当前启用的不同，请核对工序是否有变化。'
    case 'ROUTE_VERSION_CHANGED':
      return message.includes('启用版本ID：无')
        ? '这条工艺路线目前没有启用的版本，请核对生产时使用的版本。'
        : '生产时使用的工艺版本与当前版本不同，请核对工艺要求有哪些变化。'
    case 'PRODUCTION_OVER_LIMIT':
      return withProcess(
        message.match(/^工序\s*(.*?)\s*复核产量/)?.[1],
        '复核后的产量超过了工序上限，请核对报工数量。'
      )
    case 'PRODUCTION_ZERO_CONFIRMED':
      return withProcess(message.match(/^工序“([^”]+)”/)?.[1], '确认产量为零，请核对实际产量。')
    case 'LOSS_SOURCE_NOT_FORMED':
      return withProcess(message.match(/^([^（(：:]+)[（(：:]/)?.[1], '缺少已复核的报工记录，损耗待核实。')
    case 'REPORT_UNAPPROVED':
      return '有报工记录尚未通过复核，对应的产量没有计入已批准产量。'
    case 'PRODUCTION_INCOMPLETE':
      return '已复核的产量还没达到计划要求，请核对实际完成数量。'
    case 'PQC_INCOMPLETE':
      return '还有必检项目未完成，请核对检验记录。'
    case 'DEVIATION_OPEN':
      return '还有偏差未关闭，请在上市放行前核实处理结果。'
    case 'STAGE1_SIMULATION_ZERO_REVIEW':
      return '旧版模拟报工缺少当时的工序明细，请人工核对模拟损耗。'
    case 'MATERIAL_LIST_MISSING':
      return '这张工单缺少生产用料清单，请核对用料记录。'
    case 'PICK_LIST_MISSING':
      return '没有找到可用的领料单，请核对领料记录。'
    case 'PICK_LIST_SOURCE_ABSENT':
      return '找不到原先关联的领料单，请核对领料记录。'
    case 'PICK_LIST_CHANGED':
      return '领料单已修改，本次仍使用原来的领料记录，请核对变更内容。'
    case 'PICK_LIST_UNAPPROVED':
      return '领料单尚未审核，暂未关联到工单。'
    case 'PICK_LIST_MATERIAL_MISSING':
      if (message.includes('实领记录')) return '部分物料缺少实领记录，请核对领料或工序间的流转登记。'
      if (message.includes('计量单位')) return '工单用料缺少计量单位，请补全用料信息。'
      return message.includes('领料单')
        ? '领料单上的物料信息不完整，暂未关联到工单。'
        : '请补全工单上的物料信息。'
    case 'PICK_LIST_MATERIAL_CONFLICT':
      return message.includes('单位')
        ? '同一物料的计量单位不一致，请核对用料清单。'
        : '领料单中有本工单未选用的物料，请核对领料明细。'
    case 'PRODUCTION_REPORT_REQUIRED':
      return withProcess(message.match(/^工序“([^”]+)”/)?.[1], '还没有报工，请先填写报工记录。')
  }

  // 阻断原因可能有多项。保留具体原因和处理建议，不显示记录定位信息。
  const reason = message
    .replace(/[（(]\s*[A-Z_]+\s*#\d+\s*[）)]/g, '')
    .replace(/[（(]\d+[）)]/g, '')
    .replace(/复核确认数量为[\d.]+，未达到应完成数量[\d.]+/g, '复核产量未达到计划要求')
    .replace('分配指向的正式生产来源事件缺失。请恢复分配对应的生产来源后重新申请', '找不到产量分配对应的报工记录，请核对后重新申请。')
    .replace('当前输出分配与工序身份不唯一或不一致。请核对当前分配', '无法确定产量分配对应的工序，请核对分配记录。')
    .replace('签名来源缺少订单工序归属', '签名记录没有注明所属工序')
    .replace('签名损耗工序快照与当前订单工序不一致', '签名记录中的工序与本工单不符')
    .replace('签名生产损耗数量或原因快照缺失、不一致', '签名记录中的损耗数量或原因缺失，或与报工记录不符')
    .replace('生产电子签名与正式提交来源或完整性证据不一致', '报工电子签名未通过核验')
    .replace('生产反馈提交或生产组长 APPROVED 复核缺少正式签名证据', '报工或组长复核缺少有效签名')
    .replace(
      '损耗来源未形成当前活跃订单的生产反馈、签名提交、分配和生产复核唯一闭环。请修复正式生产反馈追溯后重新申请',
      '报工、签名、产量分配和复核记录无法一一对应，请核对后重新申请。'
    )
    .replace('当前有个报工被修改，无法完工。请驳回或者批准此项修改', '报工修改还在等待审核，请先审核这次修改。')
    .replace(/<[^>]*>/g, '')
    .replace(/编码|编号|[^\p{Script=Han}Ⅰ-Ⅻ“”，。：；、！？（）]/gu, '')
    .replace(/（）/g, '')
  return /\p{Script=Han}/u.test(reason) ? reason : '无法识别异常原因，请联系管理员核实。'
}
