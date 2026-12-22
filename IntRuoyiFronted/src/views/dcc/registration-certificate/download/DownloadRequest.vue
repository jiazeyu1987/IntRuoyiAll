<template>
  <DownloadDialog
    :model-value="true" :certificate-id="certificateId" v-bind="catalog"
    :initial-ids="initialIds" :loading="loading" :error="error"
    :submit-request="submitRequest" @refresh="reload" @success="submitted = true"
    @update:model-value="emit('close', submitted)"
  />
</template>

<script setup lang="ts">
import { onMounted, ref, shallowRef } from 'vue'
import { getRegistrationDownloadOptions } from '@/api/dcc/registrationCertificate'
import { getRegistrationArchive, type Id, type RegistrationArchive } from '@/api/dcc/registrationCertificate/archive'
import { resolveRegistrationCertificateUserMessage } from '../shared/state'
import DownloadDialog from './DownloadDialog.vue'
import { same } from '../detail/materials'
import { applyOptions, downloadCatalog } from './catalog'
import { createDownloadSubmitter } from './submit'
import type { DownloadSubmission } from './types'

const props = defineProps<{
  certificateId: Id
  projectCodeId?: Id
  archives: RegistrationArchive[]
  initialIds: Id[]
}>()
const emit = defineEmits<{ close: [submitted: boolean] }>()
const loading = ref(true)
const error = ref('')
const submitted = ref(false)
const catalog = shallowRef(downloadCatalog(props.archives))
let revisions = new Map<string, string>()
const send = createDownloadSubmitter(props.certificateId, props.projectCodeId)
const submitRequest = (data: DownloadSubmission) => send(data, revisions)

async function reload() {
  loading.value = true
  error.value = ''
  revisions.clear()
  try {
    // Re-read the authorized related versions. A lost permission must also remove the old names.
    const readVersion = async (id: Id) => {
      const archive = await getRegistrationArchive(props.certificateId, id)
      if (!same(archive.version.id, id)) throw new Error('关联版本已变动，请刷新材料后重新确认')
      return archive
    }
    const root = await readVersion(props.archives[0].version.id)
    const others = await Promise.all(root.relatedVersionIds.map(readVersion))
    const fresh = downloadCatalog([root, ...others])
    const ids = fresh.files.map(file => file.id)
    const options = ids.length ? await getRegistrationDownloadOptions(props.certificateId, ids) : []
    const checked = applyOptions(fresh.files, options)
    revisions = checked.revisions
    catalog.value = { ...fresh, files: checked.files }
  } catch (cause) {
    error.value = resolveRegistrationCertificateUserMessage(cause, '读取材料申请状态失败，请重新加载')
  } finally {
    loading.value = false
  }
}
onMounted(reload)
</script>
