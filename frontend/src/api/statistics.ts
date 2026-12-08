import { request } from './auth'

export type Progress = { totalConcepts: number; completedConcepts: number; remainingConcepts: number; percentage: number }
export type Statistics = {
  subjectId: number; subjectName: string; timeZone: string; from: string; to: string
  progress: Progress
  areas: { areaId: number; name: string; progress: Progress; units: { unitId: number; name: string; progress: Progress }[] }[]
  periodCompletedConcepts: number; activeDays: number; inactiveDays: number
  days: { date: string; completedConcepts: number }[]
  quiz?: { answered: number; correct: number; accuracy: number | null; dueReviews: number;
    mistakes: { conceptCode: string; title: string; count: number }[]
    conceptAttempts: { conceptCode: string; title: string; answered: number; incorrect: number }[]
    unitAttempts: { unitCode: string; name: string; answered: number; incorrect: number }[] } | null
}
export const loadStatistics = (subjectId: number, token: string, from: string, to: string, signal?: AbortSignal) =>
  request<Statistics>(`/statistics/subjects/${subjectId}?from=${from}&to=${to}`, {
    headers: { Authorization: 'Bearer ' + token }, signal,
  })
