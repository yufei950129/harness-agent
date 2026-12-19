import { request } from './request'

export interface UploadedAttachment {
  attachmentId: string
  name: string
  relativePath: string
  mimeType: string
  size: number
  image: boolean
}

/** 上传附件到当前会话工作区，返回智能体可读取的路径。 */
export function uploadAttachment(
  file: File,
  sessionId: string,
): Promise<UploadedAttachment> {
  const form = new FormData()
  form.append('file', file)
  form.append('sessionId', sessionId)
  return request.post<UploadedAttachment>('/attachments/upload', form, {
    timeout: 120000,
  })
}
