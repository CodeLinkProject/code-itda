import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { getSavedRepositories, listOwnedRepositories, saveRepositories } from '../api/github-repositories'
import type { RepositoryBrief, RepositoryPage, SavedRepositories } from '../api/github-repositories'

type Props = { token: string; disabled: boolean; onSaved: (saved: SavedRepositories, activate: boolean) => void; onSavingChange: (saving: boolean) => void }

export default function GitHubRepositoryPicker({ token, disabled, onSaved, onSavingChange }: Props) {
  const [saved, setSaved] = useState<SavedRepositories | null>(null)
  const [picked, setPicked] = useState<RepositoryBrief[]>([])
  const [directory, setDirectory] = useState<RepositoryPage | null>(null)
  const [page, setPage] = useState<number | null>(null)
  const [savedAttempt, setSavedAttempt] = useState(0)
  const [listAttempt, setListAttempt] = useState(0)
  const edited = useRef(false)
  const [loadingList, setLoadingList] = useState(false)
  const [saving, setSaving] = useState(false)
  const [loadError, setLoadError] = useState('')
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  useEffect(() => {
    const controller = new AbortController()
    getSavedRepositories(token, controller.signal).then(data => {
      if (!controller.signal.aborted) { setSaved(data); if (!edited.current) setPicked(data.repositories); setLoadError(''); onSaved(data, false) }
    }).catch(cause => { if (!controller.signal.aborted) setLoadError(cause instanceof Error ? cause.message : '저장한 목록을 불러오지 못했습니다.') })
    return () => controller.abort()
  }, [token, savedAttempt, onSaved])
  useEffect(() => {
    if (page === null) return
    const controller = new AbortController()
    listOwnedRepositories(token, page, controller.signal).then(data => {
      if (!controller.signal.aborted) { setDirectory(data); setPicked(current => current.map(picked => data.repositories.find(repo => repo.repositoryId === picked.repositoryId) ?? picked)); setLoadingList(false); setError('') }
    }).catch(cause => {
      if (!controller.signal.aborted) { setError(cause instanceof Error ? cause.message : '저장소 목록을 불러오지 못했습니다.'); setLoadingList(false) }
    })
    return () => controller.abort()
  }, [token, page, listAttempt])

  function load(next: number) { setPage(next); setLoadingList(true); setError(''); setListAttempt(value => value + 1) }
  function toggle(repository: RepositoryBrief) {
    edited.current = true
    setMessage(''); setError('')
    setPicked(current => current.some(r => r.repositoryId === repository.repositoryId) ? current.filter(r => r.repositoryId !== repository.repositoryId) : current.length < 2 ? [...current, repository] : current)
  }
  async function save() {
    if (saving || disabled) return
    setSaving(true); setError(''); setMessage('')
    onSavingChange(true)
    try {
      const data = await saveRepositories(token, picked)
      edited.current = false
      setSaved(data); setPicked(data.repositories); onSaved(data, true)
      setMessage(data.repositories.length ? '분석할 저장소를 저장했습니다.' : '저장한 선택 목록을 비웠습니다.')
    } catch (cause) { setError(cause instanceof Error ? cause.message : '선택을 저장하지 못했습니다.') }
    finally { setSaving(false); onSavingChange(false) }
  }
  const locked = disabled || saving
  return <section className="mb-8 rounded-2xl border border-slate-200 bg-white p-6 sm:p-8" aria-labelledby="repository-picker-title">
    <h2 id="repository-picker-title" className="text-xl font-bold">연결 계정의 공개 저장소</h2>
    <p className="mt-3 text-sm leading-7 text-slate-600">내 GitHub 계정이 소유한 공개 저장소를 최대 2개 저장해 다음 학습에서도 사용할 수 있어요.</p>
    {loadError && <div role="alert" className="mt-4 text-sm text-red-700"><p>{loadError}</p><button disabled={locked} onClick={() => setSavedAttempt(v => v + 1)} className="mt-2 underline">다시 불러오기</button></div>}
    {!saved && !loadError && <p role="status" className="mt-4 text-sm text-slate-500">저장한 선택을 확인하고 있어요…</p>}
    {saved && (!saved.connected ? <p className="mt-4 text-sm leading-7 text-slate-600"><Link to="/settings" className="font-bold text-emerald-800 underline">설정에서 GitHub를 연결</Link>하면 목록을 선택할 수 있습니다. 아래에서 공개 저장소 주소를 직접 입력해 분석할 수도 있어요.</p> : <fieldset disabled={locked} className="mt-5 space-y-5">
      <div className="flex flex-wrap items-center gap-3"><button type="button" onClick={() => load(1)} disabled={loadingList} className="rounded-lg border border-slate-300 px-4 py-2 text-sm font-semibold">{directory ? '최신 목록 불러오기' : '공개 저장소 불러오기'}</button><span className="text-sm text-slate-500">{directory?.login ?? saved.login} · 선택 {picked.length}/2</span></div>
      <div className="flex flex-wrap gap-2" aria-label="선택한 저장소">{picked.map(repo => <span key={repo.repositoryId} className="inline-flex max-w-full items-center gap-2 rounded-lg bg-emerald-50 px-3 py-2 text-sm text-emerald-900"><span className="break-all">{repo.fullName}</span><button type="button" onClick={() => toggle(repo)} aria-label={repo.fullName + ' 선택 해제'} className="font-bold">×</button></span>)}{picked.length === 0 && <p className="text-sm text-slate-500">선택한 저장소가 없습니다.</p>}</div>
      {loadingList ? <p role="status" className="text-sm text-slate-500">GitHub 공개 저장소를 불러오고 있어요…</p> : directory && <>
        <ul className="max-h-96 space-y-2 overflow-y-auto">{directory.repositories.map(repo => {
          const checked = picked.some(r => r.repositoryId === repo.repositoryId)
          return <li key={repo.repositoryId} className="rounded-xl border border-slate-200 p-4"><label className="flex cursor-pointer items-start gap-3"><input type="checkbox" className="mt-1 h-4 w-4 shrink-0 accent-emerald-700" checked={checked} disabled={!checked && picked.length >= 2} onChange={() => toggle(repo)} /><span className="min-w-0"><span className="break-all text-sm font-bold">{repo.fullName}</span>{repo.description && <span className="mt-1 block text-sm leading-6 text-slate-500">{repo.description}</span>}<span className="mt-2 block text-xs text-slate-500">{repo.language ?? '언어 정보 없음'}{repo.archived ? ' · 보관된 저장소' : ''}{repo.fork ? ' · 포크' : ''}</span></span></label></li>
        })}</ul>
        {directory.repositories.length === 0 && <p className="text-sm text-slate-500">이 페이지에 표시할 공개 저장소가 없습니다.</p>}
        <div className="flex items-center gap-4 text-sm"><button type="button" disabled={directory.page <= 1} onClick={() => load(directory.page - 1)} className="rounded-lg border px-3 py-2 disabled:opacity-40">이전</button><span>{directory.page}페이지</span><button type="button" disabled={!directory.hasNext} onClick={() => load(directory.page + 1)} className="rounded-lg border px-3 py-2 disabled:opacity-40">다음</button></div>
        {directory.limited && <p className="text-sm text-amber-800">목록 조회 한도에 도달했습니다. 필요한 공개 저장소는 주소를 직접 입력해 분석할 수 있어요.</p>}
      </>}
      <div className="flex flex-wrap gap-3"><button type="button" onClick={() => void save()} className="rounded-xl bg-emerald-700 px-5 py-3 text-sm font-bold text-white">{saving ? '저장 중…' : '선택 저장하고 사용'}</button><button type="button" onClick={() => { edited.current = true; setPicked([]); setMessage('') }} className="rounded-xl border border-slate-300 px-5 py-3 text-sm font-semibold">모두 선택 해제</button></div>
      <p className="text-xs leading-6 text-slate-500">변경 후 저장을 눌러 적용하세요. 빈 목록을 저장하면 기존 선택을 지웁니다. GitHub 연결 해제 시 선택 목록도 지워집니다.</p>
    </fieldset>)}
    {error && <p role="alert" className="mt-4 text-sm text-red-700">{error}</p>}{message && <p role="status" className="mt-4 text-sm text-emerald-800">{message}</p>}
  </section>
}
