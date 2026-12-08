export class LearningApiError extends Error {
  readonly code: string
  readonly status: number

  constructor(code: string, message: string, status = 0) {
    super(message)
    this.name = 'LearningApiError'
    this.code = code
    this.status = status
  }
}

export function errorMessage(error: unknown) {
  if (error instanceof LearningApiError) return error.message
  return '학습 화면을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'
}
