import type { UploadUserFile } from 'element-plus'
import type { Ref } from 'vue'
import type { UploadDraftFile } from '@/api/dcc/registrationCertificate'
import { is510k, isFdaExempt, isFiling, type CertificateFacts } from '../shared/facts'

type UploadMaterial = UploadUserFile & { draftFileId?: string | number; viewDraft?: () => void }
type Slots = Record<string, Ref<UploadMaterial[]>>

export function activeSlots(facts: CertificateFacts): string[] {
  if (isFiling(facts)) return []
  if (facts.certificateType === 'DOMESTIC')
    return ['file', 'domesticModelFiles', 'domesticTechnicalFiles', 'domesticInstructionFiles', 'domesticOtherFiles']
  if (facts.certificateType === 'CE')
    return ['file', 'ceProductProofFiles', 'ceProductListProofFiles', 'ceDocFiles', 'ceIfuFiles', 'ceOtherFiles']
  if (isFdaExempt(facts)) return ['fdaListingFiles']
  return ['file', 'fdaSummaryFiles', is510k(facts) ? 'fdaIndicationsFiles' : 'fdaLabelingFiles', 'fdaOtherFiles']
}

export function restoreMaterials(facts: CertificateFacts, slots: Slots, files: UploadDraftFile[],
                                 view: (file: UploadDraftFile) => void) {
  const active = activeSlots(facts)
  if (files.some(file => !active.includes(file.slot) || !slots[file.slot]))
    throw new Error('草稿材料与当前证件类型不符，请重新打开核对')
  for (const slot of Object.values(slots)) slot.value = []
  for (const file of files) {
    slots[file.slot].value.push({
      name: file.name, size: Number(file.size), status: 'success',
      draftFileId: file.id, viewDraft: () => view(file)
    })
  }
}

// 暂存过的材料仅引用本人草稿内的文件编号。服务端从草稿读取原分类，不接收客户端改分类。
export function appendMaterials(payload: FormData, facts: CertificateFacts, slots: Slots, savingDraft: boolean) {
  const identities: Array<[string, string | number]> = []
  for (const slot of activeSlots(facts)) {
    let primary = true
    for (const file of slots[slot].value) {
      if (file.draftFileId != null) {
        payload.append('draftFileIds', String(file.draftFileId))
        identities.push([slot, 'saved-' + file.draftFileId])
        continue
      }
      if (file.status === 'uploading' || file.status === 'fail' || !file.raw || !file.raw.size)
        throw new Error('文件“' + file.name + '”尚未完成上传或内容为空，请检查后重试')
      const field = slot === 'file' && !savingDraft && !primary ? 'additionalPrimaryFiles' : slot
      payload.append(field, file.raw)
      identities.push([slot, file.raw.uid])
      primary = false
    }
  }
  return identities
}
