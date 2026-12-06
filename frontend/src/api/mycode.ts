import { request } from './auth'

export type PublicRepository = { owner: string; name: string }
type Match = {
  code: { path: string; startLine: number; endLine: number; evidenceLine: number; snippet: string; explanation: string; indirect: boolean; signalCount: number }
  url: string
}
export type MyCodeResult = {
  conceptCode: string; conceptTitle: string; method: string; elapsedMillis: number
  repositories: { repository: string; commitSha: string | null; analyzedAt: string | null; scannedFiles: number; eligibleFiles: number; partial: boolean; cached: boolean; warning: string; errorCode: string | null; errorMessage: string | null; matches: Match[] }[]
}
export const analyzePublicCode = (token: string, conceptCode: string, repositories: PublicRepository[], refresh: boolean, signal?: AbortSignal) =>
  request<MyCodeResult>('/experiments/github-a/analyze', {
    method: 'POST', headers: { Authorization: 'Bearer ' + token },
    body: JSON.stringify({ conceptCode, repositories, refresh }), signal,
  })

export function parsePublicRepositories(input: string): PublicRepository[] {
  const lines = input.split(/\r?\n/).map(line => line.trim()).filter(Boolean)
  if (lines.length < 1 || lines.length > 2) throw new Error('공개 저장소를 한 줄에 하나씩, 최대 2개 입력해주세요.')
  const repositories = lines.map(line => {
    let path = line
    if (line.startsWith('https://')) {
      const url = new URL(line)
      if (url.hostname !== 'github.com' || url.port || url.username || url.password || url.search || url.hash) throw new Error('GitHub 공개 저장소의 기본 주소를 입력해주세요.')
      path = url.pathname.replace(/^\/+|\/+$/g, '')
    }
    const parts = path.split('/')
    if (parts.length !== 2 || !/^[A-Za-z0-9][A-Za-z0-9-]{0,38}$/.test(parts[0]) || !/^[A-Za-z0-9_.-]{1,100}$/.test(parts[1]) || ['.', '..'].includes(parts[1])) throw new Error('owner/repository 또는 https://github.com/owner/repository 형식으로 입력해주세요.')
    return { owner: parts[0], name: parts[1] }
  })
  if (new Set(repositories.map(r => `${r.owner}/${r.name}`.toLowerCase())).size !== repositories.length) throw new Error('같은 저장소는 한 번만 선택해주세요.')
  return repositories
}
