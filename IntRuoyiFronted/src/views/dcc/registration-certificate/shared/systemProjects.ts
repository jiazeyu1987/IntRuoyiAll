import type { CertificateFacts } from './facts'

// A saved choice takes precedence over product snapshots, even when explicitly cleared.
export function systemProjectIds(facts: CertificateFacts, primary?: number | string): string[] {
  const products = facts.projectProducts ?? []
  const previous = products.map((item) => item.projectCodeId)
  if (facts.projectProduct) previous.push(facts.projectProduct.projectCodeId)
  const ids = facts.projectCodeIds ?? (previous.length ? previous : primary == null ? [] : [primary])
  return [...new Set(ids.filter((id) => id != null && String(id).trim()).map(String))]
}
