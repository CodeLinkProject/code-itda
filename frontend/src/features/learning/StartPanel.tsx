import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { useLearningApi } from './api'
import { LearningIcon } from './LearningIcon'
import { CountPicker, InlineError } from './LearningUi'
import type { Overview, SessionMode } from './types'
import { useActionSignal } from './useResource'

export function StartPanel({ overview, mode, availableCount }: {
  overview: Overview
  mode: SessionMode
  availableCount: number
}) {
  const learningApi = useLearningApi()
  const [count, setCount] = useState(overview.defaultCount)
  const [pending, setPending] = useState(false)
  const [error, setError] = useState<unknown>()
  const navigate = useNavigate()
  const action = useActionSignal()

  async function start() {
    const signal = action.current?.signal
    if (pending || !signal || signal.aborted) return
    setPending(true)
    setError(undefined)
    try {
      const session = await learningApi.start(count, mode, signal)
      if (!signal.aborted) void navigate('/quiz/' + session.id)
    } catch (failure) {
      if (!signal.aborted) setError(failure)
    } finally {
      if (!signal.aborted) setPending(false)
    }
  }

  if (overview.activeSessionId) {
    return <Link className="learning-button primary wide" to={'/quiz/' + overview.activeSessionId}>
      학습 이어하기 <LearningIcon name="arrow" size={19} />
    </Link>
  }

  if (availableCount === 0) {
    return <p className="learning-empty"><LearningIcon name="info" size={18} />지금 풀 수 있는 문제가 없어요.</p>
  }

  return (
    <div className="start-panel">
      <CountPicker counts={overview.allowedCounts} value={count} setValue={setCount} disabled={pending} />
      {availableCount < count && <p className="field-note">지금 풀 수 있는 {availableCount}문제만 출제돼요.</p>}
      <InlineError error={error} />
      <button className="learning-button primary wide" type="button" disabled={pending} onClick={() => void start()}>
        {pending ? '출제 중…' : mode === 'MIXED' ? '학습 시작' : '복습 시작'} <LearningIcon name="arrow" size={19} />
      </button>
    </div>
  )
}
