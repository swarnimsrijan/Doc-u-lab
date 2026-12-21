import { computed, ref } from 'vue'
import { documents } from '../../api/client'
import type { DocumentDetail } from '../../api/types'
import { errorMessage } from '../../shared/errors'
import { isOwnerOrAdmin } from '../documents/documentTypes'

/** Loads one document and its REST actions (rename, download, delete) for the document page. */
export function useDocument(id: string) {
  const doc = ref<DocumentDetail | null>(null)
  const loadError = ref<string | null>(null)
  const actionError = ref<string | null>(null)
  const isOwner = computed(() => isOwnerOrAdmin(doc.value?.myAccess))

  async function load() {
    try {
      doc.value = await documents.get(id)
    } catch (e) {
      loadError.value = errorMessage(e, 'Could not load the document.', { status: { 404: 'Document not found.' } })
    }
  }

  async function rename(title: string): Promise<boolean> {
    if (!doc.value || !title.trim()) return false
    actionError.value = null
    try {
      doc.value = { ...doc.value, ...(await documents.rename(id, title.trim())) }
      return true
    } catch (e) {
      actionError.value = errorMessage(e, 'Rename failed.')
      return false
    }
  }

  /** Downloads the saved file; `beforeDownload` waits for the latest typing to be saved. */
  async function download(beforeDownload: () => Promise<unknown>) {
    actionError.value = null
    try {
      await beforeDownload()
      const { blob, filename } = await documents.download(id)
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = filename
      a.click()
      URL.revokeObjectURL(url)
    } catch (e) {
      actionError.value = errorMessage(e, 'Download failed.')
    }
  }

  async function remove(): Promise<boolean> {
    actionError.value = null
    try {
      await documents.remove(id)
      return true
    } catch (e) {
      actionError.value = errorMessage(e, 'Delete failed.')
      return false
    }
  }

  return { doc, loadError, actionError, isOwner, load, rename, download, remove }
}
