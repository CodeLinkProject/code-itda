import { useCallback, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { ApiError, request } from '../api/auth'
import { hasMyCodeConsent } from './myCodeConsent'

type Analysis = { id: number; modelKey: string }
type Options = { capabilities: { externalAvailable: boolean; externalModel: string } }
type Match = { verdict: { relevant: boolean; uncertain: boolean; explanation: string } | null; chunk: { repository: string; path: string; startLine: number; endLine: number; commit: string; code: string } }

const pendingSearches = new Set<string>()

export function ConceptCodeSearch({ token, conceptCode, memberId, autoSearch = false }: { token: string; conceptCode: string; memberId: number; autoSearch?: boolean }) {
  const [busy, setBusy] = useState(autoSearch)
  const lock = useRef(false)
  const [error, setError] = useState('')
  const [missing, setMissing] = useState(false)
  const [matches, setMatches] = useState<Match[] | null>(null)
  const [index, setIndex] = useState(0)
  const search = useCallback(async () => {
    if (lock.current) return
    if (!hasMyCodeConsent(memberId)) { setError('설정의 MyCode 설정에서 OpenAI 전송에 동의해주세요.'); setBusy(false); return }
    const searchKey = token + ':' + conceptCode
    if (pendingSearches.has(searchKey)) {
      setError('이 개념을 이미 검색하고 있습니다. 완료 후 다시 시도해주세요.')
      setBusy(false)
      return
    }
    pendingSearches.add(searchKey)
    lock.current = true
    setBusy(true); setError(''); setMissing(false); setMatches(null); setIndex(0)
    const headers = { Authorization: 'Bearer ' + token }
    try {
      const [options, analyses] = await Promise.all([
        request<Options>('/mycode/options', { headers }),
        request<Analysis[]>('/mycode/repositories', { headers }),
      ])
      if (!options.capabilities.externalAvailable) throw new Error('실제 AI 검색을 사용할 수 없습니다. MyCode 설정을 확인해주세요.')
      const ids = analyses.filter(item => item.modelKey === options.capabilities.externalModel).map(item => item.id).slice(0, 10)
      if (!ids.length) { setMissing(true); return }
      const result = await request<{ verified: Match[] }>('/mycode/search', {
        method: 'POST', headers,
        body: JSON.stringify({ analysisIds: ids, conceptCode, conceptText: '', includeDescription: true, external: true, consent: true }),
      })
      setMatches(result.verified.filter(item => item.verdict?.relevant && !item.verdict.uncertain))
    } catch (cause) {
      setError(cause instanceof ApiError && cause.status === 429
        ? '호출 한도를 초과했습니다. 잠시 후 다시 시도해주세요.'
        : cause instanceof Error ? cause.message : '검색하지 못했습니다. 다시 시도해주세요.')
    } finally { pendingSearches.delete(searchKey); lock.current = false; setBusy(false) }
  }, [token, conceptCode, memberId])
  useEffect(() => {
    if (!autoSearch) return
    const timer = window.setTimeout(() => { void search() }, 0)
    return () => window.clearTimeout(timer)
  }, [autoSearch, search])
  const item = matches?.[index]
  const line = item && (item.chunk.startLine === item.chunk.endLine ? `L${item.chunk.startLine}` : `L${item.chunk.startLine}-L${item.chunk.endLine}`)
  return <div className="mt-4 min-w-0 space-y-4">
    {(!autoSearch || error || missing) && <button type="button" onClick={search} disabled={busy} className="rounded-xl bg-emerald-700 px-5 py-3 text-sm font-bold text-white disabled:opacity-50">{busy ? '검색 중…' : autoSearch ? '다시 시도' : '내 코드 검색'}</button>}
    {busy && <p role="status">관련 코드를 검색하고 있어요…</p>}
    {error && <p role="alert" className="text-sm text-red-700">{error}</p>}
    {missing && <p className="text-sm">실제 AI 모드로 분석한 저장소가 없습니다. <Link className="font-bold text-emerald-700 underline" to="/mycode">MyCode에서 저장소 분석하기</Link></p>}
    {matches?.length === 0 && <p role="status">이 개념과 관련된 검증된 코드를 찾지 못했습니다.</p>}
    {item && <article className="min-w-0 rounded-xl border border-emerald-100 bg-emerald-50 p-4">
      <h3 className="font-bold text-emerald-900">내 코드</h3>
      <p className="mt-2 break-all text-sm font-semibold">{item.chunk.repository}</p>
      <a className="block break-all text-sm text-emerald-800 underline" target="_blank" rel="noreferrer" href={'https://github.com/' + item.chunk.repository + '/blob/' + item.chunk.commit + '/' + item.chunk.path.split('/').map(encodeURIComponent).join('/') + '#' + line}>{item.chunk.path} · {line}</a>
      <pre tabIndex={0} className="mt-3 max-w-full overflow-x-auto rounded-lg bg-slate-900 p-4 text-sm text-emerald-100"><code>{item.chunk.code}</code></pre>
      <h3 className="mt-4 font-bold text-emerald-900">설명</h3><p className="mt-2 whitespace-pre-wrap text-sm leading-6">{item.verdict?.explanation}</p>
      <div className="mt-4 flex items-center justify-between gap-3 text-sm"><button type="button" disabled={index === 0} onClick={() => setIndex(index - 1)} className="rounded-lg border px-3 py-2 disabled:opacity-40">이전</button><span>{index + 1} / {matches?.length}</span><button type="button" disabled={index === (matches?.length ?? 0) - 1} onClick={() => setIndex(index + 1)} className="rounded-lg border px-3 py-2 disabled:opacity-40">다음</button></div>
    </article>}
  </div>
}
