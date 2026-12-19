/** 分页结果通用结构 */
export interface PageResult<T> {
  records: T[]
  total: number
  current: number
  size: number
}

/** 后端统一响应结构（按实际后端约定调整） */
export interface ApiResponse<T> {
  code: number
  message: string
  data: T
}
