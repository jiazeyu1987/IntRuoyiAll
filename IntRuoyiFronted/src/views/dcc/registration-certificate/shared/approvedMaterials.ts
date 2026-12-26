import { getRegistrationArchive, type Id } from '@/api/dcc/registrationCertificate/archive'
import { approvedVersionFiles } from '../detail/materials'

export async function getApprovedMaterials(certificateId: Id, versionId: Id, snapshotId: Id) {
  const archive = await getRegistrationArchive(certificateId, versionId)
  return approvedVersionFiles(archive, versionId, snapshotId)
}
