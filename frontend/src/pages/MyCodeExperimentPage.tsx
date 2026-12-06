import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { listSubjects, loadMap } from '../api/concepts'
import type { ConceptTile } from '../api/concepts'
import { analyzePublicCode, parsePublicRepositories } from '../api/mycode'
import type { MyCodeResult } from '../api/mycode'
import GitHubRepositoryPicker from '../components/GitHubRepositoryPicker'
import { analyzeSavedRepositories } from '../api/github-repositories'
import type { SavedRepositories } from '../api/github-repositories'

export default function MyCodeExperimentPage({ token }: { token: string }) {
  const [params] = useSearchParams()
  const [concepts, setConcepts] = useState<ConceptTile[] | null>(null)
  const [requestedCode, setRequestedCode] = useState(params.get('concept') ?? '')
  const [repositories, setRepositories] = useState('')
  const [result, setResult] = useState<MyCodeResult | null>(null)
  const [error, setError] = useState('')
  const [loadError, setLoadError] = useState('')
  const [attempt, setAttempt] = useState(0)
  const [busy, setBusy] = useState(false)
  const [savingSelection, setSavingSelection] = useState(false)
  const [repositoryMode, setRepositoryMode] = useState<'manual' | 'saved'>('manual')
  const [savedRepositories, setSavedRepositories] = useState<SavedRepositories | null>(null)
  const modeTouched = useRef(false)
  const selectionChanged = useCallback((saved: SavedRepositories, activate: boolean) => {
    setSavedRepositories(saved)
    if (activate || !modeTouched.current) setRepositoryMode(saved.repositories.length ? 'saved' : 'manual')
    if (activate) setResult(null)
  }, [])
  const analysis = useRef<AbortController | null>(null)
  const code = concepts?.some(c => c.conceptCode === requestedCode) ? requestedCode : concepts?.[0]?.conceptCode ?? ''
  useEffect(() => {
    const controller = new AbortController()
    listSubjects(token, controller.signal).then(async subjects => {
      const db = subjects.find(s => s.subjectCode === 'DB')
      if (!db) return []
      const map = await loadMap(db.subjectId, token, controller.signal)
      return map.areas.flatMap(a => a.units.flatMap(u => u.concepts))
    }).then(items => {
      if (!controller.signal.aborted) { setConcepts(items); setLoadError('') }
    }).catch(cause => {
      if (!controller.signal.aborted) setLoadError(cause instanceof Error ? cause.message : '개념을 불러오지 못했습니다.')
    })
    return () => controller.abort()
  }, [token, attempt])
  useEffect(() => () => analysis.current?.abort(), [])

  async function analyze(refresh: boolean) {
    if (busy || savingSelection || !code) return
    setError('')
    let selected
    try {
      if (repositoryMode === 'saved') {
        if (!savedRepositories?.repositories.length) throw new Error('저장소를 선택하고 저장해주세요.')
      } else selected = parsePublicRepositories(repositories)
    }
    catch (cause) { setError(cause instanceof Error ? cause.message : '저장소 주소를 확인해주세요.'); return }
    const controller = new AbortController()
    analysis.current = controller
    setBusy(true); setResult(null)
    try {
      const data = repositoryMode === 'saved'
        ? await analyzeSavedRepositories(token, code, refresh, controller.signal)
        : await analyzePublicCode(token, code, selected ?? [], refresh, controller.signal)
      if (!controller.signal.aborted) setResult(data)
    } catch (cause) {
      if (!controller.signal.aborted) setError(cause instanceof Error ? cause.message : '코드를 분석하지 못했습니다.')
    } finally { if (!controller.signal.aborted) setBusy(false) }
  }
  function downloadResult() {
    if (!result) return
    const url = URL.createObjectURL(new Blob([JSON.stringify(result, null, 2)], { type: 'application/json' }))
    const link = document.createElement('a')
    link.href = url
    link.download = `mycode-a-${result.conceptCode}.json`
    link.click()
    URL.revokeObjectURL(url)
  }

  return <main className="mx-auto min-h-dvh max-w-6xl px-5 py-7 pb-16 sm:px-8">
    <nav className="mb-8 flex flex-wrap justify-between gap-4 border-b border-slate-200 pb-5" aria-label="학습 메뉴"><Link to="/" className="text-xl font-extrabold text-emerald-800">코드잇다.</Link><div className="flex flex-wrap gap-4 text-sm font-semibold"><Link to="/concepts">개념맵</Link><Link to="/statistics">통계</Link><Link to="/settings">설정</Link></div></nav>
    <header className="mb-8"><span className="rounded-full bg-amber-100 px-3 py-1 text-xs font-bold text-amber-900">개발자 A 실험</span><h1 className="mt-4 text-3xl font-extrabold">개념과 연결되는 내 코드</h1><p className="mt-3 max-w-3xl leading-7 text-slate-600">공개 저장소에서 개념 관련 구문을 찾아 근거를 보여줍니다. 코드의 의미나 설계의 올바름을 확정하는 분석은 아니므로 원문을 함께 확인하세요.</p></header>
    {loadError ? <div role="alert" className="mb-6 rounded-xl bg-red-50 p-5 text-red-800"><p>{loadError}</p><button className="mt-3 underline" onClick={() => setAttempt(v => v + 1)}>다시 불러오기</button></div> : concepts === null ? <p role="status" className="mb-6">개념을 불러오고 있어요…</p> : concepts.length === 0 ? <p className="mb-6">등록된 데이터베이스 개념이 없습니다.</p> : null}
    <GitHubRepositoryPicker token={token} disabled={busy} onSaved={selectionChanged} onSavingChange={setSavingSelection} />
    <form className="mb-8 rounded-2xl border border-slate-200 bg-white p-6 sm:p-8" onSubmit={event => { event.preventDefault(); void analyze(false) }} aria-busy={busy}>
      <fieldset disabled={busy || savingSelection || !concepts?.length} className="space-y-5">
        <label className="block text-sm font-semibold">학습 개념<select className="mt-2 w-full rounded-xl border border-slate-300 bg-white p-3" value={code} onChange={e => { setRequestedCode(e.target.value); setResult(null); setError('') }}>{concepts?.map(c => <option key={c.conceptId} value={c.conceptCode}>{c.conceptCode} · {c.title}</option>)}</select></label>
        <div className="flex flex-wrap gap-5 text-sm font-semibold" role="group" aria-label="분석 저장소 선택 방식"><label className="flex items-center gap-2"><input type="radio" name="repositoryMode" checked={repositoryMode === 'saved'} disabled={!savedRepositories?.repositories.length} onChange={() => { modeTouched.current = true; setRepositoryMode('saved'); setResult(null); setError('') }} />저장한 저장소 ({savedRepositories?.repositories.length ?? 0})</label><label className="flex items-center gap-2"><input type="radio" name="repositoryMode" checked={repositoryMode === 'manual'} onChange={() => { modeTouched.current = true; setRepositoryMode('manual'); setResult(null); setError('') }} />주소 직접 입력</label></div>
        {repositoryMode === 'manual' ? <label className="block text-sm font-semibold">공개 GitHub 저장소<textarea className="mt-2 min-h-28 w-full rounded-xl border border-slate-300 bg-white p-3 font-mono text-sm" required maxLength={500} placeholder={'owner/repository\nhttps://github.com/owner/another-repository'} value={repositories} onChange={e => { modeTouched.current = true; setRepositories(e.target.value); setResult(null); setError('') }} aria-describedby="repository-hint" /></label> : <ul className="space-y-2 rounded-xl bg-emerald-50 p-4 text-sm font-semibold text-emerald-900">{savedRepositories?.repositories.map(repo => <li key={repo.repositoryId} className="break-all">{repo.fullName}</li>)}</ul>}
        <p id="repository-hint" className="text-sm leading-6 text-slate-500">기본 브랜치에서 저장소별 최대 12개 파일을 읽습니다. 직접 입력은 공개 저장소를 한 줄에 하나씩 최대 2개 지원합니다.</p>
        <div className="flex flex-wrap gap-3"><button type="submit" className="rounded-xl bg-emerald-700 px-5 py-3 text-sm font-bold text-white disabled:opacity-50">분석하기</button><button type="button" onClick={() => void analyze(true)} className="rounded-xl border border-slate-300 px-5 py-3 text-sm font-bold">최신 코드로 재분석</button></div>
        <p className="text-xs leading-6 text-slate-500">최근 수집 결과는 최대 10분 재사용합니다. 최신 코드로 재분석하면 GitHub에서 다시 가져옵니다.</p>
      </fieldset>
      {busy && <p role="status" className="mt-5 text-sm font-semibold text-emerald-800">공개 코드를 수집하고 관련 구문을 찾고 있어요…</p>}
      {error && <p role="alert" className="mt-5 text-sm text-red-700">{error}</p>}
    </form>
    {result && <section aria-label="MyCode 분석 결과"><div className="mb-2 flex flex-wrap items-center justify-between gap-3"><h2 className="text-2xl font-bold">{result.conceptTitle}</h2><button type="button" onClick={downloadResult} className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-semibold">비교용 JSON 저장</button></div><p className="mb-6 text-sm text-slate-500">{result.conceptCode} · 키워드 근거 기반 · {(result.elapsedMillis / 1000).toFixed(1)}초</p>
      <div className="space-y-8">{result.repositories.map(repo => <article key={repo.repository} className="rounded-2xl border border-slate-200 bg-white p-5 sm:p-7">
        <h3 className="break-all text-xl font-bold">{repo.repository}</h3>
        {repo.errorMessage ? <p role="alert" className="mt-4 text-sm text-red-700">{repo.errorMessage}</p> : <>
          <p className="mt-2 text-xs leading-6 text-slate-500">수집 {repo.scannedFiles} / 대상 {repo.eligibleFiles}개 파일 · 커밋 {repo.commitSha?.slice(0, 8)} · {repo.analyzedAt && new Date(repo.analyzedAt).toLocaleString('ko-KR')}{repo.cached ? ' · 최근 수집 결과' : ''}</p>
          {repo.partial && <p className="mt-3 rounded-lg bg-amber-50 p-3 text-sm leading-6 text-amber-900">{repo.warning}</p>}
          {repo.matches.length === 0 ? <p className="mt-5 rounded-xl bg-slate-50 p-5 text-sm leading-7">수집한 {repo.scannedFiles}개 파일에서 관련 코드 단서를 찾지 못했습니다. 파일 범위·언어·여러 줄 구문에 따라 실제 코드가 있어도 찾지 못할 수 있습니다.</p> : <div className="mt-6 space-y-6">{repo.matches.map(match => <section key={match.code.path} className="overflow-hidden rounded-xl border border-slate-200">
            <div className="flex flex-wrap items-center justify-between gap-3 bg-slate-50 p-4"><h4 className="break-all font-mono text-sm font-bold">{match.code.path}</h4><a href={match.url} target="_blank" rel="noreferrer" className="text-sm font-bold text-emerald-800 underline">GitHub 원문 L{match.code.evidenceLine}</a></div>
            <p className="px-4 pt-4 text-xs font-semibold text-emerald-800">{match.code.indirect ? '간접 단서 · 추가 검토 필요' : '관련 구문 발견'}</p><p className="p-4 text-sm leading-7 text-slate-700">{match.code.explanation}</p>
            <pre className="overflow-x-auto bg-slate-950 p-4 text-xs leading-7 text-slate-100"><code>{match.code.snippet.split('\n').map((line, index) => <span key={index} className={'block ' + (match.code.startLine + index === match.code.evidenceLine ? 'bg-emerald-900/60' : '')}><span aria-hidden="true" className="mr-5 inline-block w-8 select-none text-right text-slate-500">{match.code.startLine + index}</span>{line}</span>)}</code></pre>
          </section>)}</div>}
        </>}
      </article>)}</div>
    </section>}
  </main>
}
