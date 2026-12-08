export type SessionStatus = 'ACTIVE' | 'COMPLETED' | 'ENDED'
export type SessionMode = 'MIXED' | 'REVIEW_ONLY'
export type QuestionSource = 'NEW' | 'REVIEW'

export interface Overview {
  subjectCode: string
  allowedCounts: number[]
  defaultCount: number
  newCount: number
  dueCount: number
  activeSessionId: string | null
}

export interface Reviews {
  dueCount: number
  upcomingCount: number
  nextDueAt: string | null
}

export interface Choice {
  number: number
  text: string
}

export interface Question {
  position: number
  questionId: string
  prompt: string
  source: QuestionSource
  options: Choice[]
}

export interface Answer {
  question: Question
  selectedOptionNumber: number
  correctOptionNumber: number
  correct: boolean
  explanation: string
  conceptCode: string
  answeredAt: string
  nextReviewAt: string
}

export interface AnswerSummary {
  position: number
  source: QuestionSource
  correct: boolean
}

export interface Session {
  id: string
  status: SessionStatus
  mode: SessionMode
  requestedCount: number
  totalCount: number
  answeredCount: number
  correctCount: number
  startedAt: string
  endedAt: string | null
  currentQuestion: Question | null
  answers: AnswerSummary[]
}

export interface LearningApi {
  overview: (signal?: AbortSignal) => Promise<Overview>
  reviews: (signal?: AbortSignal) => Promise<Reviews>
  start: (count: number, mode: SessionMode, signal?: AbortSignal) => Promise<Session>
  session: (id: string, signal?: AbortSignal) => Promise<Session>
  answer: (id: string, position: number, optionNumber: number, signal?: AbortSignal) => Promise<Answer>
  explanation: (id: string, position: number, signal?: AbortSignal) => Promise<Answer>
  end: (id: string, signal?: AbortSignal) => Promise<Session>
}

export interface MyCodeContext {
  conceptCode: string
  questionId: string
}
