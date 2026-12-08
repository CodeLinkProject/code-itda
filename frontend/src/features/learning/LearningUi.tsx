import { useEffect, useRef } from 'react'
import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { LearningIcon } from './LearningIcon'
import { errorMessage, LearningApiError } from './errors'
import type { QuestionSource } from './types'

export function PageTitle({ children }: { children: ReactNode }) {
  const heading = useRef<HTMLHeadingElement>(null)
  useEffect(() => {
    heading.current?.focus({ preventScroll: true })
  }, [])
  return <h1 ref={heading} tabIndex={-1}>{children}</h1>
}

export function BackLink({ to = '/', children = '메인으로' }: { to?: string; children?: ReactNode }) {
  return <Link className="back-link" to={to}><LearningIcon name="back" size={17} />{children}</Link>
}

export function Loading() {
  return (
    <div className="learning-state" role="status">
      <span className="learning-spinner" aria-hidden="true" />
      <p>학습 화면을 불러오는 중이에요.</p>
    </div>
  )
}

export function LoadError({ error, retry }: { error: unknown; retry: () => void }) {
  const loginRequired = error instanceof LearningApiError && ['AUTH_REQUIRED', 'MEMBER_REQUIRED'].includes(error.code)
  return (
    <div className="learning-state">
      <LearningIcon name="info" size={28} />
      <PageTitle>{loginRequired ? '로그인이 필요해요' : '화면을 불러오지 못했어요'}</PageTitle>
      <p role="alert">{errorMessage(error)}</p>
      <div className="learning-state-actions">
        {loginRequired && <Link className="learning-button primary" to="/login">로그인 화면</Link>}
        <button className="learning-button secondary" type="button" onClick={retry}>다시 시도</button>
      </div>
    </div>
  )
}

export function InlineError({ error }: { error: unknown }) {
  if (!error) return null
  return <p className="inline-error" role="alert"><LearningIcon name="info" size={17} />{errorMessage(error)}</p>
}

export function SourceBadge({ source }: { source: QuestionSource }) {
  return <span className={`source-badge source-${source.toLowerCase()}`}>{source === 'NEW' ? '신규' : '복습'}</span>
}

export function Progress({ total, answered }: { total: number; answered: number }) {
  return (
    <div className="learning-progress">
      <div><span>진행률</span><strong>{answered} / {total}문제</strong></div>
      <progress value={answered} max={total} aria-label="학습 진행률" />
    </div>
  )
}

export function CountPicker({ counts, value, setValue, disabled }: {
  counts: number[]
  value: number
  setValue: (count: number) => void
  disabled: boolean
}) {
  return (
    <fieldset className="count-picker" disabled={disabled}>
      <legend>문제 개수</legend>
      <div>
        {counts.map((count) => (
          <label key={count}>
            <input type="radio" name="problem-count" checked={value === count} onChange={() => setValue(count)} />
            <span>{count}<small>개</small></span>
          </label>
        ))}
      </div>
    </fieldset>
  )
}

export function LearningDate({ value }: { value: string }) {
  const format = new Intl.DateTimeFormat('ko-KR', { dateStyle: 'medium', timeStyle: 'short' })
  return <time dateTime={value}>{format.format(new Date(value))}</time>
}
