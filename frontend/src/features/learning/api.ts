import { useContext, useMemo } from 'react'
import { AuthTokenContext } from '../../api/session-context'
import { ApiError, request } from '../../api/auth'
import { LearningApiError } from './errors'
import type { LearningApi } from './types'

const sessionPath = (id: string) => '/sessions/' + encodeURIComponent(id)
const itemPath = (id: string, position: number) => sessionPath(id) + '/items/' + position

export function useLearningApi(): LearningApi {
  const token = useContext(AuthTokenContext)
  return useMemo(() => {
    async function call<T>(path: string, signal?: AbortSignal, method = 'GET', body?: object) {
      try {
        return await request<T>('/learning' + path, {
          method, signal, headers: { Authorization: 'Bearer ' + token },
          body: body === undefined ? undefined : JSON.stringify(body),
        })
      } catch (error) {
        if (error instanceof ApiError) throw new LearningApiError(error.code ?? 'REQUEST_FAILED', error.message, error.status)
        throw error
      }
    }

    return {
      overview: (signal) => call('/overview', signal),
      reviews: (signal) => call('/reviews', signal),
      start: (count, mode, signal) => call('/sessions', signal, 'POST', { count, mode }),
      session: (id, signal) => call(sessionPath(id), signal),
      answer: (id, position, optionNumber, signal) => call(itemPath(id, position) + '/answer', signal, 'POST', { optionNumber }),
      explanation: (id, position, signal) => call(itemPath(id, position) + '/explanation', signal),
      end: (id, signal) => call(sessionPath(id) + '/end', signal, 'POST'),
    }
  }, [token])
}
