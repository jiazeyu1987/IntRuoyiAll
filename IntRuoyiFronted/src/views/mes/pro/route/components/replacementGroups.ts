import type { InputReplacement } from '@/api/mes/pro/route/flowconfig'

// 一次只处理一个工序。同产品同方案下，共用输入的配套行（包括组合件连起来的行）共用开关。
export function replacementGroups(rows: InputReplacement[]) {
  const groups: number[][] = []
  rows.forEach((row, index) => {
    const members = [index]
    for (let i = groups.length - 1; i >= 0; i--) {
      if (groups[i].some(j => rows[j].productCode === row.productCode &&
        (rows[j].plan ?? '').trim() === (row.plan ?? '').trim() &&
        rows[j].inputIds.some(id => row.inputIds.includes(id)))) {
        members.unshift(...groups[i])
        groups.splice(i, 1)
      }
    }
    groups.push(members)
  })
  const result: { number: number; first: number; members: number[] }[] = []
  groups.sort((a, b) => a[0] - b[0]).forEach((members, i) => {
    const group = { number: i + 1, first: members[0], members }
    for (const index of members) result[index] = group
  })
  return result
}

export function updateReplacement(rows: InputReplacement[], index: number, changes: Partial<InputReplacement>) {
  const next = rows.slice()
  next[index] = { ...rows[index], ...changes }
  const { members } = replacementGroups(next)[index]
  // 配套行并入停用组时保持停用，只有操作组开关才重新启用。
  const enabled = changes.enabled ?? members.every(i => next[i].enabled !== false)
  for (const i of members) {
    if ((next[i].enabled !== false) !== enabled) next[i] = { ...next[i], enabled }
  }
  return next
}
