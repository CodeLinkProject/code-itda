const key = (memberId: number) => `codeitda.mycode.openai-consent.${memberId}`

export function hasMyCodeConsent(memberId: number) {
  try { return localStorage.getItem(key(memberId)) === 'yes' } catch { return false }
}

export function saveMyCodeConsent(memberId: number, allowed: boolean) {
  if (allowed) localStorage.setItem(key(memberId), 'yes')
  else localStorage.removeItem(key(memberId))
}
