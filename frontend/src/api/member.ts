import { request } from './auth'
import type { Member } from './auth'

export const updateNickname = (token: string, nickname: string) =>
  request<Member>('/members/me', {
    method: 'PATCH', headers: { Authorization: 'Bearer ' + token }, body: JSON.stringify({ nickname }),
  })
