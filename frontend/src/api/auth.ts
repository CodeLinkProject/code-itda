export type Member = {
  memberId: number
  email: string
  nickname: string
  createdAt: string
}

export type LoginResult = {
  accessToken: string
  tokenType: string
  expiresIn: number
}

export class ApiError extends Error {
  status: number
  retryAfterSeconds?: number
  code?: string
  constructor(status: number, message: string, retryAfterSeconds?: number, code?: string) {
    super(message)
    this.status = status
    this.retryAfterSeconds = retryAfterSeconds
    this.code = code
  }
}

export async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  let response: Response
  try {
    response = await fetch('/api/v1' + path, {
      ...options,
      cache: 'no-store',
      credentials: 'same-origin',
      headers: { 'Content-Type': 'application/json', 'X-CodeItda-Request': 'web', ...options.headers },
    })
  } catch (error) {
    if (options.signal?.aborted) throw error
    throw new Error('서버에 연결할 수 없습니다. 잠시 후 다시 시도해주세요.', { cause: error })
  }
  if (response.status === 204) return undefined as T
  const body = await response.json().catch(() => null)
  if (!response.ok) {
    const retryHeader = response.headers.get('Retry-After')
    const seconds = retryHeader && /^\d+$/.test(retryHeader) ? Number(retryHeader) : undefined
    const retryAfter = seconds !== undefined && Number.isSafeInteger(seconds) && seconds > 0 ? seconds : undefined
    throw new ApiError(response.status, body?.message ?? '요청을 처리하지 못했습니다. 다시 시도해주세요.', retryAfter, body?.code)
  }
  if (!body || !('data' in body)) throw new Error('서버 응답을 확인할 수 없습니다.')
  return body.data as T
}

export const signup = (email: string, password: string, nickname: string) =>
  request<Member>('/auth/signup', { method: 'POST', body: JSON.stringify({ email, password, nickname }) })

export const login = (email: string, password: string) =>
  request<LoginResult>('/auth/login', { method: 'POST', body: JSON.stringify({ email, password }) })

export const getMe = (token: string) =>
  request<Member>('/members/me', { headers: { Authorization: 'Bearer ' + token } })

// Serialize refresh/logout across tabs so cookie rotation does not race.
export async function withSessionLock<T>(action: () => Promise<T>): Promise<T> {
  if (navigator.locks) return navigator.locks.request('codeitda-auth', action)
  return action()
}

let pendingRefresh: Promise<LoginResult> | null = null
export function refreshSession(): Promise<LoginResult> {
  if (!pendingRefresh) {
    pendingRefresh = withSessionLock(() => request<LoginResult>('/auth/refresh', { method: 'POST' }))
      .finally(() => { pendingRefresh = null })
  }
  return pendingRefresh
}

export const logoutSession = () =>
  withSessionLock(() => request<void>('/auth/logout', { method: 'POST' }))

export const changePassword = (token: string, currentPassword: string, newPassword: string) =>
  withSessionLock(() => request<void>('/members/me/password', {
    method: 'PUT', headers: { Authorization: 'Bearer ' + token },
    body: JSON.stringify({ currentPassword, newPassword }),
  }))
