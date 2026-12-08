import { useCallback } from 'react'
import { Link, useParams } from 'react-router'
import { useLearningApi } from './api'
import { LearningIcon } from './LearningIcon'
import { BackLink, LoadError, Loading, PageTitle, SourceBadge } from './LearningUi'
import { useResource } from './useResource'

export function QuizResultPage() {
  const learningApi = useLearningApi()
  const { sessionId = '' } = useParams()
  const load = useCallback((signal: AbortSignal) => learningApi.session(sessionId, signal), [learningApi, sessionId])
  const { state, retry } = useResource(load)

  if (state.status === 'loading') return <Loading />
  if (state.status === 'error') return <><BackLink /><LoadError error={state.error} retry={retry} /></>
  const session = state.data
  const sessionUrl = '/quiz/' + session.id
  const ended = session.status === 'ENDED'
  const accuracy = session.answeredCount > 0 ? Math.round(session.correctCount / session.answeredCount * 100) : null

  if (session.status === 'ACTIVE') {
    return (
      <div className="learning-state">
        <PageTitle>학습이 진행 중이에요</PageTitle>
        <p>학습을 마치면 결과를 볼 수 있어요.</p>
        <Link className="learning-button primary" to={sessionUrl}>학습 이어하기 <LearningIcon name="arrow" /></Link>
      </div>
    )
  }

  return (
    <div className="learning-stack narrow">
      <BackLink />
      <header className="result-hero">
        <span className="card-icon"><LearningIcon name={ended ? 'flag' : 'check'} size={23} /></span>
        <PageTitle>{ended ? '학습을 종료했어요' : '학습을 완료했어요'}</PageTitle>
        <p>{session.answeredCount > 0 ? '제출한 답을 바탕으로 복습 일정을 정했어요.' : '제출한 답안이 없어요.'}</p>
      </header>
      <div className="metric-grid three">
        <div className="learning-card metric"><span>푼 문제</span><strong>{session.answeredCount}<small>/{session.totalCount}</small></strong></div>
        <div className="learning-card metric"><span>맞힌 문제</span><strong>{session.correctCount}<small>개</small></strong></div>
        <div className="learning-card metric"><span>정답률</span><strong>{accuracy ?? '—'}{accuracy !== null && <small>%</small>}</strong></div>
      </div>
      {session.answers.length > 0 && (
        <section className="learning-card answers-card">
          <h2>문제별 결과</h2>
          <ol>
            {session.answers.map(({ position, source, correct }) => (
              <li key={position}>
                <Link to={`${sessionUrl}/explanations/${position}?from=result`}>
                  <span className={`result-mark ${correct ? 'correct' : 'incorrect'}`}>
                    <LearningIcon name={correct ? 'check' : 'cross'} size={17} />
                  </span>
                  <span>문제 {position}</span>
                  <SourceBadge source={source} />
                  <span className="result-answer-label">{correct ? '정답' : '오답'}</span>
                  <LearningIcon name="arrow" size={16} />
                </Link>
              </li>
            ))}
          </ol>
        </section>
      )}
      <div className="action-row result-actions">
        <Link className="learning-button secondary" to="/reviews"><LearningIcon name="review" /> 복습 일정</Link>
        <Link className="learning-button primary" to="/">메인으로 <LearningIcon name="arrow" /></Link>
      </div>
    </div>
  )
}
