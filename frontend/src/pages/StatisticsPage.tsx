import { Link } from 'react-router'
import { useEffect, useState } from 'react'
import { listSubjects } from '../api/concepts'
import type { Subject } from '../api/concepts'
import { loadStatistics } from '../api/statistics'
import type { Progress, Statistics } from '../api/statistics'
import { useLearningSettings } from '../hooks/useLearningSettings'

function todayInSeoul() {
  return new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date())
}
function Meter({ progress, label }: { progress: Progress; label: string }) {
  return <div className="mt-3"><div className="mb-2 flex justify-between gap-3 text-sm"><span>{progress.completedConcepts} / {progress.totalConcepts}개 완료</span><strong>{progress.percentage}%</strong></div><progress className="h-2.5 w-full accent-emerald-600" value={progress.completedConcepts} max={Math.max(progress.totalConcepts, 1)} aria-label={label + ' 진행률'} /></div>
}

export default function StatisticsPage({ token }: { token: string }) {
  const [subjects, setSubjects] = useState<Subject[] | null>(null)
  const [selected, setSelected] = useState<number | null>(null)
  const settings = useLearningSettings(token)
  const [chosenPeriod, setPeriod] = useState<number | null>(null)
  const period = chosenPeriod ?? settings?.statisticsDays ?? 90
  const [to, setTo] = useState(todayInSeoul)
  const [attempt, setAttempt] = useState(0)
  const [subjectError, setSubjectError] = useState('')
  const [result, setResult] = useState<{ key: string; data?: Statistics; error?: string } | null>(null)
  const subjectId = selected ?? subjects?.[0]?.subjectId
  const start = new Date(to + 'T00:00:00Z')
  start.setUTCDate(start.getUTCDate() - period + 1)
  const from = start.toISOString().slice(0, 10)
  const key = `${subjectId}:${from}:${to}:${attempt}:${token}`
  const current = result?.key === key ? result : null

  useEffect(() => {
    const controller = new AbortController()
    listSubjects(token, controller.signal).then(data => {
      if (!controller.signal.aborted) { setSubjects(data); setSubjectError('') }
    }).catch(cause => {
      if (!controller.signal.aborted) setSubjectError(cause instanceof Error ? cause.message : '과목을 불러오지 못했습니다.')
    })
    return () => controller.abort()
  }, [token, attempt])
  useEffect(() => {
    if (subjectId === undefined) return
    const controller = new AbortController()
    loadStatistics(subjectId, token, from, to, controller.signal).then(data => {
      if (!controller.signal.aborted) setResult({ key, data })
    }).catch(cause => {
      if (!controller.signal.aborted) setResult({ key, error: cause instanceof Error ? cause.message : '통계를 불러오지 못했습니다.' })
    })
    return () => controller.abort()
  }, [subjectId, token, from, to, key])

  const data = current?.data
  const error = subjectError || current?.error
  const shades = ['bg-slate-100', 'bg-emerald-200', 'bg-emerald-400', 'bg-emerald-600', 'bg-emerald-800']
  function refresh() { setTo(todayInSeoul()); setAttempt(value => value + 1) }
  return <div className="mx-auto max-w-6xl px-5 py-7 pb-16 sm:px-8">
    <header className="mb-8"><p className="text-xs font-bold tracking-widest text-emerald-700">MY LEARNING</p><h1 className="mt-3 text-3xl font-extrabold">쌓여가는 나의 학습</h1><p className="mt-3 leading-7 text-slate-600">완료한 개념과 날짜별 학습 기록을 확인해보세요.</p></header>
    <div className="mb-6 flex flex-wrap items-center gap-3">
      <label className="flex items-center gap-2 text-sm font-semibold">과목<select className="rounded-lg border border-slate-300 bg-white p-2" value={subjectId ?? ''} onChange={e => setSelected(Number(e.target.value))}>{!subjects?.length && <option value="">과목 없음</option>}{subjects?.map(s => <option key={s.subjectId} value={s.subjectId}>{s.name}</option>)}</select></label>
      <label className="flex items-center gap-2 text-sm font-semibold">활동 기간<select className="rounded-lg border border-slate-300 bg-white p-2" value={period} onChange={e => { setPeriod(Number(e.target.value)); setTo(todayInSeoul()) }}>{[30, 90, 365].map(n => <option key={n} value={n}>최근 {n}일</option>)}</select></label>
      <button className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-semibold" onClick={refresh}>새로고침</button>
    </div>
    {error ? <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-5 text-red-800"><p>{error}</p><button onClick={refresh} className="mt-3 underline">다시 시도</button></div> : subjects?.length === 0 ? <p className="rounded-xl bg-white p-6">등록된 과목이 없습니다.</p> : !data ? <p role="status" className="rounded-xl bg-white p-6">통계를 불러오고 있어요…</p> : <>
      <section aria-label="전체 학습 요약" className="mb-8 rounded-2xl border border-emerald-200 bg-white p-6">
        <h2 className="text-xl font-bold">{data.subjectName} 전체 진행률</h2><p className="mt-2 text-sm text-slate-500">기간과 관계없이 지금까지 완료한 개념을 집계합니다.</p>
        <dl className="my-5 grid grid-cols-3 gap-3 text-center">{[['전체 개념', data.progress.totalConcepts], ['완료', data.progress.completedConcepts], ['미완료', data.progress.remainingConcepts]].map(([label, count]) => <div key={label} className="rounded-xl bg-slate-50 p-3"><dt className="text-sm text-slate-500">{label}</dt><dd className="mt-2 text-2xl font-bold text-emerald-800">{count}</dd></div>)}</dl>
        <Meter progress={data.progress} label={data.subjectName} />
        {data.progress.completedConcepts === 0 && <p className="mt-4 text-sm text-slate-600">아직 완료한 개념이 없어요. <Link className="font-bold text-emerald-700 underline" to="/concepts">첫 개념 학습하기</Link></p>}
      </section>
      {data.quiz && <section aria-labelledby="quiz-progress-title" className="mb-8 rounded-2xl border border-slate-200 bg-white p-5">
        <h2 id="quiz-progress-title">문제풀이 통계</h2>
        <dl className="my-4 grid grid-cols-2 gap-3 sm:grid-cols-4">
          <div><dt>풀이</dt><dd>{data.quiz.answered}문제</dd></div>
          <div><dt>정답</dt><dd>{data.quiz.correct}문제</dd></div>
          <div><dt>정답률</dt><dd>{data.quiz.accuracy === null ? '—' : data.quiz.accuracy + '%'}</dd></div>
          <div><dt><Link className="underline" to="/reviews">지금 복습</Link></dt><dd>{data.quiz.dueReviews}문제</dd></div>
        </dl>
        {data.quiz.mistakes.length > 0 && <>
          <h3>오답이 많은 개념</h3>
          <ul className="mt-2 space-y-2">{data.quiz.mistakes.map(item =>
            <li key={item.conceptCode}>{item.title} · {item.count}회</li>)}</ul>
        </>}
      </section>}
      <section aria-labelledby="activity-title" className="mb-8 rounded-2xl border border-slate-200 bg-white p-6">
        <h2 id="activity-title" className="text-xl font-bold">개념 학습 잔디</h2><p className="mt-2 text-sm text-slate-500">{data.from} ~ {data.to} · 한국 시간 기준</p>
        <p className="my-4 text-sm leading-7">기간 내 완료 <strong>{data.periodCompletedConcepts}개</strong> · 학습한 날 <strong>{data.activeDays}일</strong> · 학습하지 않은 날 <strong>{data.inactiveDays}일</strong></p>
        <div className="overflow-x-auto pb-3"><div className="grid w-max grid-flow-col grid-rows-7 gap-1" role="img" aria-label={`날짜별 개념 완료 수. ${data.activeDays}일 학습, ${data.periodCompletedConcepts}개 완료. 아래 날짜별 기록에서 상세 확인 가능.`}>
          {Array.from({ length: (new Date(data.from + 'T00:00:00Z').getUTCDay() + 6) % 7 }, (_, i) => <span key={'pad' + i} className="h-4 w-4" />)}
          {data.days.map(day => <span key={day.date} title={`${day.date}: ${day.completedConcepts}개 완료`} className={'h-4 w-4 rounded-sm border border-black/5 ' + shades[Math.min(day.completedConcepts, 4)]} />)}
        </div></div>
        <div className="mt-2 flex items-center gap-2 text-xs text-slate-500"><span>0개</span>{shades.map(shade => <span key={shade} className={'h-3 w-3 rounded-sm ' + shade} />)}<span>4개 이상</span></div>
        <p className="mt-4 text-sm leading-6 text-slate-500">개념을 처음 완료한 날에 1회 기록됩니다. 같은 개념을 다시 읽거나 완료해도 활동 수는 늘어나지 않습니다.</p>
        <details className="mt-5"><summary className="cursor-pointer text-sm font-semibold text-emerald-800">날짜별 기록 보기</summary><div className="mt-3 max-h-64 overflow-auto"><table className="w-full text-left text-sm"><caption className="sr-only">날짜별 개념 최초 완료 수</caption><thead><tr><th scope="col" className="p-2">날짜 (한국 시간)</th><th scope="col" className="p-2">완료 개념 수</th></tr></thead><tbody>{[...data.days].reverse().map(day => <tr key={day.date} className="border-t border-slate-100"><th scope="row" className="p-2 font-normal">{day.date}</th><td className="p-2">{day.completedConcepts}개</td></tr>)}</tbody></table></div></details>
      </section>
      <section aria-labelledby="areas-title"><h2 id="areas-title" className="mb-4 text-xl font-bold">영역·단원별 진행률</h2><div className="grid gap-5 md:grid-cols-2">{data.areas.map(area => <article key={area.areaId} className="rounded-2xl border border-slate-200 bg-white p-6"><h3 className="text-lg font-bold">{area.name}</h3><Meter progress={area.progress} label={area.name} /><ul className="mt-5 space-y-5 border-t border-slate-100 pt-5">{area.units.map(unit => <li key={unit.unitId}><h4 className="text-sm font-semibold">{unit.name}</h4><Meter progress={unit.progress} label={unit.name} /></li>)}</ul></article>)}</div></section>
    </>}
  </div>
}
