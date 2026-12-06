import { request } from './auth'

export type LearningSettings = { conceptFilter: 'all' | 'remaining' | 'completed'; statisticsDays: 30 | 90 | 365 }
export const loadSettings = (token: string, signal?: AbortSignal) => request<LearningSettings>('/members/me/settings', {
  headers: { Authorization: 'Bearer ' + token }, signal,
})
export const saveSettings = (token: string, settings: LearningSettings) => request<LearningSettings>('/members/me/settings', {
  method: 'PUT', headers: { Authorization: 'Bearer ' + token }, body: JSON.stringify(settings),
})
