import { request } from './auth'

export type Subject = { subjectId: number; subjectCode: string; name: string }
export type ConceptTile = { conceptId: number; conceptCode: string; title: string; summary: string; completed: boolean }
export type Unit = { unitId: number; unitCode: string; name: string; concepts: ConceptTile[] }
export type Area = { areaId: number; areaCode: string; name: string; units: Unit[] }
export type ConceptMap = {
  subjectId: number; subjectCode: string; name: string
  totalConcepts: number; completedConcepts: number; areas: Area[]
}
export type ConceptDetail = {
  conceptId: number; conceptCode: string; title: string; summary: string; content: string
  example: string; dialectNote: string; subjectId: number; subjectName: string; areaName: string
  unitName: string; completed: boolean; completedAt: string | null
}
const bearer = (token: string) => ({ Authorization: 'Bearer ' + token })
export const listSubjects = (token: string, signal?: AbortSignal) =>
  request<Subject[]>('/subjects', { headers: bearer(token), signal })
export const loadMap = (id: number, token: string, signal?: AbortSignal) =>
  request<ConceptMap>('/subjects/' + id + '/concept-map', { headers: bearer(token), signal })
export const loadConcept = (id: number, token: string, signal?: AbortSignal) =>
  request<ConceptDetail>('/concepts/' + id, { headers: bearer(token), signal })
export const completeConcept = (id: number, token: string) =>
  request<{ conceptId: number; completed: boolean; completedAt: string }>('/concepts/' + id + '/completion', {
    method: 'PUT', headers: bearer(token),
  })
