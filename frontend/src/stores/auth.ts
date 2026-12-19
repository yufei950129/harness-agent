import { ref } from 'vue'
import { defineStore } from 'pinia'
import {
  login as apiLogin,
  logout as apiLogout,
  me as apiMe,
} from '@/api/auth'

const TOKEN_KEY = 'token'
const USERNAME_KEY = 'username'
const ROLES_KEY = 'roles'
const PERMISSIONS_KEY = 'permissions'

export const useAuthStore = defineStore('auth', () => {
  const token = ref(localStorage.getItem(TOKEN_KEY) || '')
  const username = ref(localStorage.getItem(USERNAME_KEY) || '')
  const roles = ref<string[]>(readArray(ROLES_KEY))
  const permissions = ref<string[]>(readArray(PERMISSIONS_KEY))

  function setAuth(nextToken: string, nextUsername: string) {
    token.value = nextToken
    username.value = nextUsername
    roles.value = []
    permissions.value = []
    localStorage.setItem(TOKEN_KEY, nextToken)
    localStorage.setItem(USERNAME_KEY, nextUsername)
    localStorage.removeItem(ROLES_KEY)
    localStorage.removeItem(PERMISSIONS_KEY)
  }

  function clear() {
    token.value = ''
    username.value = ''
    roles.value = []
    permissions.value = []
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(USERNAME_KEY)
    localStorage.removeItem(ROLES_KEY)
    localStorage.removeItem(PERMISSIONS_KEY)
  }

  async function loadProfile() {
    if (!token.value) return
    const profile = await apiMe()
    username.value = profile.username
    roles.value = profile.roles ?? []
    permissions.value = profile.permissions ?? []
    localStorage.setItem(USERNAME_KEY, username.value)
    localStorage.setItem(ROLES_KEY, JSON.stringify(roles.value))
    localStorage.setItem(PERMISSIONS_KEY, JSON.stringify(permissions.value))
  }

  function hasPermi(permission: string) {
    return permissions.value.some((value) => {
      if (value === '*:*:*') return true
      const pattern = value
        .replace(/[.+^${}()|[\]\\]/g, '\\$&')
        .replace(/\*/g, '.*')
      return new RegExp(`^${pattern}$`).test(permission)
    })
  }

  async function login(u: string, p: string, captchaId: string, captchaCode: string) {
    const result = await apiLogin(u, p, captchaId, captchaCode)
    setAuth(result.token, result.username)
    await loadProfile()
  }

  async function logout() {
    try {
      await apiLogout()
    } finally {
      clear()
    }
  }

  return {
    token,
    username,
    roles,
    permissions,
    setAuth,
    clear,
    loadProfile,
    hasPermi,
    login,
    logout,
  }
})

function readArray(key: string): string[] {
  try {
    const value = JSON.parse(localStorage.getItem(key) || '[]')
    return Array.isArray(value) ? value.map(String) : []
  } catch {
    return []
  }
}
