import { useCallback } from 'react'
import { useLearningApi } from './api'
import { LearningIcon } from './LearningIcon'
import { BackLink, LearningDate, LoadError, Loading, PageTitle } from './LearningUi'
import { StartPanel } from './StartPanel'
import { useResource } from './useResource'

export function LearningReviewsPage() {
  const learningApi = useLearningApi()
  const loadReviews = useCallback(async (signal: AbortSignal) => {
    const [overview, reviews] = await Promise.all([learningApi.overview(signal), learningApi.reviews(signal)])
    return { overview, reviews }
  }, [learningApi])
  const { state, retry } = useResource(loadReviews)
  if (state.status === 'loading') return <Loading />
  if (state.status === 'error') return <LoadError error={state.error} retry={retry} />
  const { overview, reviews } = state.data

  return (
    <div className="learning-stack narrow">
      <BackLink />
      <header className="page-heading">
        <PageTitle>복습 일정</PageTitle>
        <p>제출한 답에 따라 다음 복습 시각이 정해져요.</p>
      </header>
      <div className="metric-grid two">
        <div className="learning-card metric"><span>지금 복습 가능</span><strong>{reviews.dueCount}<small>문제</small></strong></div>
        <div className="learning-card metric"><span>복습 예정</span><strong>{reviews.upcomingCount}<small>문제</small></strong></div>
      </div>
      <section className="learning-card stack-card">
        <span className="card-icon amber"><LearningIcon name="review" /></span>
        <div>
          <h2>복습 문제 풀기</h2>
          <p>복습 예정일이 가장 오래 지난 문제부터 시작해요.</p>
        </div>
        <StartPanel overview={overview} mode="REVIEW_ONLY" availableCount={reviews.dueCount} />
      </section>
      {reviews.nextDueAt && <p className="date-note">다음 복습 예정 <LearningDate value={reviews.nextDueAt} /></p>}
    </div>
  )
}
