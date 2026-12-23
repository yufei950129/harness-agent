import { request } from './request'

export interface ChatGroup {
  groupId: string
  name: string
  workspaceDir: string
  pinned: boolean
}

export function listChatGroups(): Promise<ChatGroup[]> {
  return request.get<ChatGroup[]>('/chat-groups/list')
}

export function createChatGroup(name: string): Promise<ChatGroup> {
  return request.post<ChatGroup>('/chat-groups/add', { name })
}

export function updateChatGroup(groupId: string, name: string): Promise<ChatGroup> {
  return request.put<ChatGroup>(`/chat-groups/update/${encodeURIComponent(groupId)}`, { name })
}

export function deleteChatGroup(groupId: string): Promise<void> {
  return request.delete<void>(`/chat-groups/remove/${encodeURIComponent(groupId)}`)
}

export function updateChatGroupPinned(
  groupId: string,
  pinned: boolean,
): Promise<ChatGroup> {
  return request.put<ChatGroup>(`/chat-groups/pin/${encodeURIComponent(groupId)}`, { pinned })
}

export function updateChatGroupArchived(
  groupId: string,
  archived: boolean,
): Promise<void> {
  return request.put<void>(`/chat-groups/archive/${encodeURIComponent(groupId)}`, { archived })
}
