import { request } from './auth'
import type { MyCodeResult } from './mycode'

export type RepositoryBrief = { repositoryId: number; owner: string; name: string; fullName: string; url: string }
export type OwnedRepository = RepositoryBrief & { description: string | null; language: string | null; archived: boolean; fork: boolean }
export type RepositoryPage = { login: string; page: number; hasNext: boolean; limited: boolean; repositories: OwnedRepository[] }
export type SavedRepositories = { connected: boolean; githubUserId: number | null; login: string | null; repositories: (RepositoryBrief & { selectedAt: string })[] }
const headers = (token: string) => ({ Authorization: 'Bearer ' + token })
export const getSavedRepositories = (token: string, signal?: AbortSignal) => request<SavedRepositories>('/members/me/github/repository-selections', { headers: headers(token), signal })
export const listOwnedRepositories = (token: string, page: number, signal?: AbortSignal) => request<RepositoryPage>(`/members/me/github/repositories?page=${page}`, { headers: headers(token), signal })
export const saveRepositories = (token: string, selected: RepositoryBrief[]) => request<SavedRepositories>('/members/me/github/repository-selections', {
  method: 'PUT', headers: headers(token), body: JSON.stringify({ repositories: selected.map(({ owner, name }) => ({ owner, name })) }),
})
export const analyzeSavedRepositories = (token: string, conceptCode: string, refresh: boolean, signal?: AbortSignal) => request<MyCodeResult>('/experiments/github-a/analyze-saved', {
  method: 'POST', headers: headers(token), body: JSON.stringify({ conceptCode, refresh }), signal,
})
