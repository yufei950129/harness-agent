import { request } from './request'

export interface SkillType {
  id: string
  label: string
}

export interface SkillRepository {
  id: number
  type: string
  location: string
  skillCount?: number
  error?: string
}

export interface Skill {
  name: string
  description: string
  source: string
  repoId: number
  enabled: boolean
  defaultAvailable: boolean
  manual?: boolean
  versionNote?: string
}

export interface CreateSkillInput {
  name: string
  description: string
  versionNote?: string
  content: string
  resources?: SkillResourceInput[]
  removeResources?: string[]
}

export interface SkillResourceInput {
  path: string
  content: string
  binary: boolean
}

export interface SkillResourceInfo {
  path: string
  sizeBytes: number
  binary: boolean
}

export interface SkillDetail extends Skill {
  content: string
  resources: SkillResourceInfo[]
}

export function listSkillTypes(): Promise<SkillType[]> {
  return request.get<SkillType[]>('/skills/types/list')
}

export function listRepositories(): Promise<SkillRepository[]> {
  return request.get<SkillRepository[]>('/skills/repositories/list')
}

export function addRepository(type: string, location: string): Promise<SkillRepository> {
  return request.post<SkillRepository>('/skills/repositories/add', { type, location })
}

export function deleteRepository(id: number): Promise<void> {
  return request.delete<void>(`/skills/repositories/remove/${id}`)
}

export function listSkills(): Promise<Skill[]> {
  return request.get<Skill[]>('/skills/list')
}

export function setSkillEnabled(name: string, enabled: boolean): Promise<void> {
  return request.put<void>(`/skills/enabled/${encodeURIComponent(name)}`, { enabled })
}

export function createManualSkill(data: CreateSkillInput): Promise<Skill> {
  return request.post<Skill>('/skills/add', data)
}

export function getSkillDetail(name: string): Promise<SkillDetail> {
  return request.get<SkillDetail>(`/skills/detail/${encodeURIComponent(name)}`)
}

export function updateManualSkill(
  name: string,
  data: Omit<CreateSkillInput, 'name'>,
): Promise<SkillDetail> {
  return request.put<SkillDetail>(`/skills/update/${encodeURIComponent(name)}`, data)
}

export function deleteManualSkill(name: string): Promise<void> {
  return request.delete<void>(`/skills/remove/${encodeURIComponent(name)}`)
}

export function setSkillDefault(
  name: string,
  defaultAvailable: boolean,
): Promise<SkillDetail> {
  return request.put<SkillDetail>(`/skills/default/${encodeURIComponent(name)}`, {
    defaultAvailable,
  })
}
