export const fillMissingPqcChoiceValues = (currentValues: readonly string[], quantity: number): string[] => {
  if (!Number.isSafeInteger(quantity) || quantity <= 0 || currentValues.length !== quantity) {
    throw new Error('检验结果数量与当前检验数量不一致，请刷新后重试。')
  }
  return currentValues.map((value) => String(value ?? '').trim() ? value : '合格')
}
