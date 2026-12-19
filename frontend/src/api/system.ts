import { request } from './request'

export interface SystemOverview {
  menuCount: number
  roleCount: number
  userCount: number
  deptCount: number
}

export interface SystemMenu {
  id: number
  parentId: number
  menuName: string
  orderNum: number
  path: string
  component: string
  menuType: 'M' | 'C' | 'F'
  visible: '0' | '1'
  status: '0' | '1'
  perms: string
  icon: string
  createdAt: string
  updatedAt: string
}

export type SystemMenuInput = Omit<SystemMenu, 'id' | 'createdAt' | 'updatedAt'>

export interface SystemRole {
  id: number
  roleName: string
  roleKey: string
  roleSort: number
  dataScope: string
  status: '0' | '1'
  remark: string
  menuIds: number[]
  createdAt: string
  updatedAt: string
}

export type SystemRoleInput = Omit<SystemRole, 'id' | 'createdAt' | 'updatedAt'>

export interface SystemDept {
  id: number
  parentId: number
  ancestors: string
  deptName: string
  orderNum: number
  leader: string
  phone: string
  email: string
  status: '0' | '1'
  createdAt: string
  updatedAt: string
}

export type SystemDeptInput = Omit<SystemDept, 'id' | 'ancestors' | 'createdAt' | 'updatedAt'>

export interface SystemUser {
  id: number
  username: string
  nickname: string
  deptId: number | null
  deptName: string
  phone: string
  email: string
  status: '0' | '1'
  remark: string
  roleIds: number[]
  roleNames: string[]
  createdAt: string
}

export interface SystemUserCreateInput {
  username: string
  password: string
  nickname: string
  deptId: number | null
  phone: string
  email: string
  status: '0' | '1'
  remark: string
  roleIds: number[]
}

export type SystemUserUpdateInput = Omit<SystemUserCreateInput, 'username' | 'password'>

export function getSystemOverview(): Promise<SystemOverview> {
  return request.get<SystemOverview>('/system/overview')
}

export function listSystemMenus(): Promise<SystemMenu[]> {
  return request.get<SystemMenu[]>('/system/menus/list')
}

export function createSystemMenu(input: SystemMenuInput): Promise<SystemMenu> {
  return request.post<SystemMenu>('/system/menus/add', input)
}

export function updateSystemMenu(id: number, input: SystemMenuInput): Promise<SystemMenu> {
  return request.put<SystemMenu>(`/system/menus/update/${id}`, input)
}

export function deleteSystemMenu(id: number): Promise<void> {
  return request.delete<void>(`/system/menus/remove/${id}`)
}

export function listSystemRoles(): Promise<SystemRole[]> {
  return request.get<SystemRole[]>('/system/roles/list')
}

export function createSystemRole(input: SystemRoleInput): Promise<SystemRole> {
  return request.post<SystemRole>('/system/roles/add', input)
}

export function updateSystemRole(id: number, input: SystemRoleInput): Promise<SystemRole> {
  return request.put<SystemRole>(`/system/roles/update/${id}`, input)
}

export function deleteSystemRole(id: number): Promise<void> {
  return request.delete<void>(`/system/roles/remove/${id}`)
}

export function listSystemDepts(): Promise<SystemDept[]> {
  return request.get<SystemDept[]>('/system/depts/list')
}

export function createSystemDept(input: SystemDeptInput): Promise<SystemDept> {
  return request.post<SystemDept>('/system/depts/add', input)
}

export function updateSystemDept(id: number, input: SystemDeptInput): Promise<SystemDept> {
  return request.put<SystemDept>(`/system/depts/update/${id}`, input)
}

export function deleteSystemDept(id: number): Promise<void> {
  return request.delete<void>(`/system/depts/remove/${id}`)
}

export function listSystemUsers(): Promise<SystemUser[]> {
  return request.get<SystemUser[]>('/system/users/list')
}

export function createSystemUser(input: SystemUserCreateInput): Promise<SystemUser> {
  return request.post<SystemUser>('/system/users/add', input)
}

export function updateSystemUser(
  id: number,
  input: SystemUserUpdateInput,
): Promise<SystemUser> {
  return request.put<SystemUser>(`/system/users/update/${id}`, input)
}

export function resetSystemUserPassword(id: number, password: string): Promise<void> {
  return request.put<void>(`/system/users/password/${id}`, { password })
}

export function deleteSystemUser(id: number): Promise<void> {
  return request.delete<void>(`/system/users/remove/${id}`)
}
