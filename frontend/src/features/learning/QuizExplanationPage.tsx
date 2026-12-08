import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'
import concepts from '../../../../database/learning/db-concepts.json'
import { useLearningApi } from './api'
import { LearningApiError } from './errors'
import { LearningIcon } from './LearningIcon'
import { BackLink, LearningDate, LoadError, Loading, PageTitle, Progress, SourceBadge } from './LearningUi'
import { ConceptCodeSearch } from '../../components/ConceptCodeSearch'
import { useResource } from './useResource'

const conceptTitles: Record<string, string> = concepts

export function QuizExplanationPage({ token, memberId }: { token: string; memberId: number }) {
  const [open, setOpen] = useState(false)
  const dialog = useRef<HTMLDialogElement>(null)
  useEffect(() => { if (open) dialog.current?.showModal() }, [open])
  const learningApi = useLearningApi()
  const { sessionId = '', position = '' } = useParams()
  const [query] = useSearchParams()
  const sessionUrl = '/quiz/' + sessionId
  const resultUrl = sessionUrl + '/result'
  const fromResult = query.get('from') === 'result'

  const load = useCallback(async (signal: AbortSignal) => {
    const itemNumber = Number(position)
    if (!Number.isInteger(itemNumber) || itemNumber <= 0) {
      throw new LearningApiError('ITEM_NOT_FOUND', '문항을 찾을 수 없어요.', 404)
    }
    const [answer, session] = await Promise.all([
      learningApi.explanation(sessionId, itemNumber, signal),
      learningApi.session(sessionId, signal),
    ])
    return { answer, session }
  }, [learningApi, sessionId, position])

  const { state, retry } = useResource(load)
  if (state.status === 'loading') return <Loading />
  if (state.status === 'error') return <><BackLink to={sessionUrl}>학습으로</BackLink><LoadError error={state.error} retry={retry} /></>
  const { answer, session } = state.data
  const mode = answer.correct ? 'correct' : 'incorrect'
  const conceptTitle = conceptTitles[answer.conceptCode] ?? answer.conceptCode
  const continueSession = !fromResult && session.status === 'ACTIVE'

  return (
    <div className="learning-stack narrow">
      <BackLink to={fromResult ? resultUrl : '/'}>{fromResult ? '학습 결과로' : '메인으로'}</BackLink>
      <Progress total={session.totalCount} answered={session.answeredCount} />
      <section className={`answer-banner ${mode}`}>
        <span className="answer-mark"><LearningIcon name={answer.correct ? 'check' : 'cross'} size={24} /></span>
        <div>
          <div className="question-meta"><span>문제 {answer.question.position}</span><SourceBadge source={answer.question.source} /></div>
          <PageTitle>{answer.correct ? '정답이에요' : '오답이에요'}</PageTitle>
        </div>
      </section>
      <section className="learning-card question-card explanation-card">
        <h2>{answer.question.prompt}</h2>
        <ol className="choice-group">
          {answer.question.options.map(({ number, text }) => {
            const correct = answer.correctOptionNumber === number
            const selected = answer.selectedOptionNumber === number
            return (
              <li className={`choice-body ${correct ? 'choice-correct' : selected ? 'choice-incorrect' : ''}`} key={number}>
                <span className="choice-number">{number}</span>
                <span>{text}</span>
                {(correct || selected) && (
                  <span className="choice-feedback">
                    {correct && <strong>정답</strong>}
                    {selected && <strong>내 답</strong>}
                  </span>
                )}
              </li>
            )
          })}
        </ol>
        <div className="explanation-text"><h3>문제 해설</h3><p>{answer.explanation}</p></div>
      </section>
      <section className="learning-card concept-card">
        <span className="card-icon teal"><LearningIcon name="code" /></span>
        <div>
          <h2>{conceptTitle}</h2>
          <p className="concept-code">{answer.conceptCode}</p>
          <p>다음 복습 <LearningDate value={answer.nextReviewAt} /></p>
          <button type="button" className="muted-link" onClick={() => setOpen(true)}>MyCode에서 관련 코드 보기 <LearningIcon name="link" size={16} /></button>
        </div>
      </section>
      {open && <dialog ref={dialog} onClose={() => setOpen(false)} aria-labelledby="mycode-dialog-title" className="fixed inset-0 m-auto max-h-[85vh] w-[calc(100%-2rem)] max-w-2xl overflow-y-auto rounded-2xl bg-white p-5 shadow-xl backdrop:bg-black/50">
        <div className="flex items-center justify-between gap-4"><h2 id="mycode-dialog-title" className="text-lg font-bold">내 코드에서 찾기</h2><button type="button" onClick={() => dialog.current?.close()} className="rounded-lg border px-4 py-2">닫기</button></div>
        <ConceptCodeSearch token={token} memberId={memberId} conceptCode={answer.conceptCode} autoSearch />
      </dialog>}
      <Link className="learning-button primary wide" to={continueSession ? sessionUrl : resultUrl} replace={fromResult}>
        {continueSession ? '다음 문제' : '학습 결과 보기'} <LearningIcon name="arrow" size={19} />
      </Link>
    </div>
  )
}
