import { ref } from 'vue'
import { defineStore } from 'pinia'
import { listSessions, type SessionSummary } from '@/api/trajectory'
import { listChatGroups, type ChatGroup } from '@/api/chatGroup'

export const useHarnessStore = defineStore('harness', () => {
  const sessions = ref<SessionSummary[]>([])
  const groups = ref<ChatGroup[]>([])

  async function loadSessions() {
    sessions.value = await listSessions()
  }

  async function loadGroups() {
    groups.value = await listChatGroups()
  }

  return {
    sessions,
    groups,
    loadSessions,
    loadGroups,
  }
})
