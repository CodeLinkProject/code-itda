import { Link } from 'react-router'
import { useLearningApi } from './api'
import { LearningIcon } from './LearningIcon'
import { LoadError, Loading, PageTitle } from './LearningUi'
import { StartPanel } from './StartPanel'
import { useResource } from './useResource'

export function LearningHomePage() {
  const learningApi = useLearningApi()
  const { state, retry } = useResource(learningApi.overview)
  if (state.status === 'loading') return <Loading />
  if (state.status === 'error') return <LoadError error={state.error} retry={retry} />
  const overview = state.data

  return (
    <div className="home-content">
      <section className="learning-hero">
        <div className="hero-text">
          <span className="hero-subject"><span />데이터베이스</span>
          <PageTitle>오늘의 CS 학습</PageTitle>
          <p>데이터 모델링부터 SQL까지.<br />새 문제를 풀고, 잊기 전에 다시 복습해요.</p>
        </div>
        <div className="hero-graphic" aria-hidden="true">
          <div className="hero-orbit outer" />
          <div className="hero-orbit inner" />
          <div className="hero-database"><LearningIcon name="database" size={84} /></div>
          <div className="hero-dot one" />
          <div className="hero-dot two" />
          <div className="hero-dot three" />
        </div>
      </section>
      <div className="home-grid">
        <section className="learning-card start-card">
          <span className="card-icon teal"><LearningIcon name="book" /></span>
          <div>
            <h2>문제 풀기</h2>
            <p>데이터베이스 전 범위에서 신규 문제와 오늘 복습할 문제가 함께 나와요.</p>
          </div>
          <StartPanel overview={overview} mode="MIXED" availableCount={overview.newCount + overview.dueCount} />
        </section>
        <section className="learning-card review-card">
          <span className="card-icon amber"><LearningIcon name="review" /></span>
          <div>
            <h2>오늘의 복습</h2>
            <p>{overview.dueCount > 0 ? '복습 예정일에 도달한 문제예요.' : '지금 복습할 문제가 없어요.'}</p>
          </div>
          <div className="review-number"><strong>{overview.dueCount}</strong><span>문제</span></div>
          <Link className="learning-button secondary wide" to="/reviews">
            복습 일정 보기 <LearningIcon name="arrow" size={18} />
          </Link>
        </section>
      </div>
    </div>
  )
}
