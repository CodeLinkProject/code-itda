import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { loadSettings, saveSettings } from '../api/settings'
import type { LearningSettings } from '../api/settings'

export default function LearningSettingsPanel({ token }: { token: string }) {
  const [saved, setSaved] = useState<LearningSettings | null>(null)
  const [draft, setDraft] = useState<LearningSettings | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  const [attempt, setAttempt] = useState(0)
  const saveVersion = useRef(0)
  useEffect(() => {
    const controller = new AbortController()
    const version = saveVersion.current
    loadSettings(token, controller.signal).then(value => {
      if (!controller.signal.aborted && version === saveVersion.current) { setSaved(value); setError('') }
    }).catch(cause => { if (!controller.signal.aborted && version === saveVersion.current) setError(cause instanceof Error ? cause.message : '설정을 불러오지 못했습니다.') })
    return () => controller.abort()
  }, [token, attempt])
  const current = draft ?? saved
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy || !current) return
    saveVersion.current++
    setBusy(true); setMessage(''); setError('')
    try { const result = await saveSettings(token, current); setSaved(result); setDraft(null); setMessage('학습 설정을 저장했습니다. 개념맵과 통계를 다시 열면 적용됩니다.') }
    catch (cause) { setError(cause instanceof Error ? cause.message : '설정을 저장하지 못했습니다.') }
    finally { setBusy(false) }
  }
  return <section className="mb-6 rounded-2xl border border-slate-200 bg-white p-6 sm:p-8" aria-labelledby="learning-settings-title">
    <h2 id="learning-settings-title" className="text-xl font-bold">학습 화면 설정</h2><p className="mt-3 text-sm leading-6 text-slate-600">계정에 저장됩니다. 각 화면에서 선택한 임시 필터는 저장된 기본값을 바꾸지 않습니다.</p>
    {current ? <form onSubmit={submit} className="mt-5"><fieldset disabled={busy} className="space-y-4">
      <label className="block text-sm font-semibold">개념맵 기본 보기<select className="mt-2 w-full rounded-xl border border-slate-300 bg-white p-3" value={current.conceptFilter} onChange={e => { setDraft({ ...current, conceptFilter: e.target.value as LearningSettings['conceptFilter'] }); setMessage('') }}><option value="all">전체 개념</option><option value="remaining">미학습 개념</option><option value="completed">완료한 개념</option></select></label>
      <label className="block text-sm font-semibold">통계 기본 활동 기간<select className="mt-2 w-full rounded-xl border border-slate-300 bg-white p-3" value={current.statisticsDays} onChange={e => { setDraft({ ...current, statisticsDays: Number(e.target.value) as LearningSettings['statisticsDays'] }); setMessage('') }}>{[30, 90, 365].map(days => <option key={days} value={days}>최근 {days}일</option>)}</select></label>
      <div className="flex flex-wrap gap-3"><button type="submit" className="rounded-xl bg-emerald-700 px-5 py-3 text-sm font-bold text-white disabled:opacity-50" disabled={busy || !draft}>{busy ? '저장 중…' : '학습 설정 저장'}</button><button type="button" className="rounded-xl border border-slate-300 px-5 py-3 text-sm font-semibold" onClick={() => { setDraft({ conceptFilter: 'all', statisticsDays: 90 }); setMessage('') }}>기본값으로 선택</button></div>
    </fieldset></form> : !error && <p role="status" className="mt-4 text-sm">설정을 불러오고 있어요…</p>}
    {message && <p role="status" className="mt-4 text-sm text-emerald-800">{message}</p>}{error && <p role="alert" className="mt-4 text-sm text-red-700">{error} <button type="button" className="underline" onClick={() => setAttempt(v => v + 1)}>다시 불러오기</button></p>}
  </section>
}
