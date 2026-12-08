import { useCallback, useState } from 'react'
import type { FormEvent } from 'react'
import { Link, Navigate, useNavigate, useParams } from 'react-router'
import { useLearningApi } from './api'
import { LearningApiError } from './errors'
import { LearningIcon } from './LearningIcon'
import { BackLink, InlineError, LoadError, Loading, PageTitle, Progress, SourceBadge } from './LearningUi'
import type { Question, Session } from './types'
import { useActionSignal, useResource } from './useResource'

export function QuizPage() {
  const learningApi = useLearningApi()
  const { sessionId = '' } = useParams()
  const load = useCallback((signal: AbortSignal) => learningApi.session(sessionId, signal), [learningApi, sessionId])
  const { state, retry } = useResource(load)

  if (state.status === 'loading') return <Loading />
  if (state.status === 'error') return <><BackLink /><LoadError error={state.error} retry={retry} /></>
  const { currentQuestion, status } = state.data
  if (status !== 'ACTIVE' || !currentQuestion) return <Navigate to={`/quiz/${sessionId}/result`} replace />

  return <QuestionForm session={state.data} question={currentQuestion} reload={retry}
    key={`${sessionId}-${currentQuestion.position}`} />
}

function QuestionForm({ session, question, reload }: { session: Session; question: Question; reload: () => void }) {
  const learningApi = useLearningApi()
  const [selected, setSelected] = useState<number>()
  const [pending, setPending] = useState<'answer' | 'end' | null>(null)
  const [confirmEnd, setConfirmEnd] = useState(false)
  const [error, setError] = useState<unknown>()
  const navigate = useNavigate()
  const action = useActionSignal()

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const signal = action.current?.signal
    if (selected === undefined || pending || !signal || signal.aborted) return
    setPending('answer')
    setError(undefined)
    try {
      await learningApi.answer(session.id, question.position, selected, signal)
      if (!signal.aborted) {
        void navigate(`/quiz/${session.id}/explanations/${question.position}`, { replace: true })
      }
    } catch (failure) {
      if (!signal.aborted) setError(failure)
    } finally {
      if (!signal.aborted) setPending(null)
    }
  }

  async function end() {
    const signal = action.current?.signal
    if (pending || !signal || signal.aborted) return
    setPending('end')
    setError(undefined)
    try {
      await learningApi.end(session.id, signal)
      if (!signal.aborted) void navigate(`/quiz/${session.id}/result`, { replace: true })
    } catch (failure) {
      if (!signal.aborted) setError(failure)
    } finally {
      if (!signal.aborted) setPending(null)
    }
  }

  const canReload = error instanceof LearningApiError &&
    ['SESSION_CLOSED', 'OUT_OF_ORDER', 'ALREADY_ANSWERED', 'CONNECTION_FAILED', 'REQUEST_FAILED'].includes(error.code)

  return (
    <div className="learning-stack narrow">
      <div className="top-actions">
        <BackLink />
        <button className="text-button" type="button" disabled={pending !== null} onClick={() => setConfirmEnd(true)}>
          학습 종료
        </button>
      </div>
      <Progress total={session.totalCount} answered={session.answeredCount} />
      {session.totalCount < session.requestedCount && <p className="field-note">{session.totalCount}문제를 풀 수 있어요.</p>}
      {confirmEnd && (
        <section className="learning-card end-confirm" aria-labelledby="end-title">
          <h2 id="end-title">여기서 학습을 종료할까요?</h2>
          <p>지금까지 제출한 답과 복습 일정은 저장돼요.</p>
          <div className="action-row">
            <button type="button" className="learning-button secondary" disabled={pending !== null}
              onClick={() => setConfirmEnd(false)}>계속 풀기</button>
            <button type="button" className="learning-button danger" disabled={pending !== null}
              onClick={() => void end()}>{pending === 'end' ? '종료 중…' : '종료하기'}</button>
          </div>
          <InlineError error={error} />
        </section>
      )}
      <section className="learning-card question-card">
        <div className="question-meta"><span>문제 {question.position}</span><SourceBadge source={question.source} /></div>
        <PageTitle>{question.prompt}</PageTitle>
        <form className="question-form" onSubmit={(event) => void submit(event)}>
          <fieldset className="choice-group" disabled={pending !== null || confirmEnd}>
            <legend className="visually-hidden">답안 선택</legend>
            {question.options.map(({ number, text }) => (
              <label className="choice-option" key={number}>
                <input type="radio" name="answer" checked={selected === number} onChange={() => setSelected(number)} />
                <span className="choice-body"><span className="choice-number">{number}</span><span>{text}</span></span>
              </label>
            ))}
          </fieldset>
          {!confirmEnd && <InlineError error={error} />}
          {canReload && <button type="button" className="text-button" onClick={reload}>학습 상태 다시 불러오기</button>}
          <button className="learning-button primary wide" type="submit"
            disabled={selected === undefined || pending !== null || confirmEnd}>
            {pending === 'answer' ? '채점 중…' : '답안 제출'} <LearningIcon name="arrow" size={19} />
          </button>
        </form>
      </section>
      {session.answeredCount > 0 && <Link className="muted-link" to={`/quiz/${session.id}/explanations/${session.answeredCount}`}>
        이전 문제 해설 보기
      </Link>}
    </div>
  )
}
