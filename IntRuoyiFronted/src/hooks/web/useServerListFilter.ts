import { ref } from 'vue'

/** Every page/query uses one instance. Superseded requests finish without publishing stale rows. */
export const useLatestListRequest = () => {
  const loading = ref(false)
  const generation = ref(0)
  const run = async <T>(load: () => Promise<T>, commit: (result: T) => void): Promise<boolean> => {
    const current = ++generation.value
    loading.value = true
    try {
      const result = await load()
      if (current !== generation.value) return false
      commit(result)
      return true
    } finally {
      if (current === generation.value) loading.value = false
    }
  }
  const invalidate = () => {
    generation.value++
    loading.value = false
  }
  return { loading, generation, run, invalidate }
}
