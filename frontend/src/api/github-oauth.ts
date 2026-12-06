import { request, withSessionLock } from './auth'
import type { LoginResult } from './auth'

export type GitHubConnection = { enabled: boolean; connected: boolean; githubUserId: number | null; login: string | null; profileUrl: string | null; linkedAt: string | null }
export type GitHubRegistration = { email: string; githubLogin: string; expiresAt: string }
export const githubAvailability = (signal?: AbortSignal) => request<{ enabled: boolean }>('/auth/github/status', { signal })
export const startGitHubLogin = () => withSessionLock(() => request<{ authorizationUrl: string }>('/auth/github/start', { method: 'POST' }))
export const githubConnection = (token: string, signal?: AbortSignal) => request<GitHubConnection>('/members/me/github', { headers: { Authorization: 'Bearer ' + token }, signal })
export const startGitHubLink = (token: string) => withSessionLock(() => request<{ authorizationUrl: string }>('/members/me/github/authorization', { method: 'POST', headers: { Authorization: 'Bearer ' + token } }))
export const pendingGitHubRegistration = (signal?: AbortSignal) => request<GitHubRegistration>('/auth/github/registration', { signal })
export const finishGitHubRegistration = (password: string, nickname: string) => withSessionLock(() => request<LoginResult>('/auth/github/registration', { method: 'POST', body: JSON.stringify({ password, nickname }) }))
export const unlinkGitHub = (token: string, currentPassword: string) => withSessionLock(() => request<void>('/members/me/github', { method: 'DELETE', headers: { Authorization: 'Bearer ' + token }, body: JSON.stringify({ currentPassword }) }))
