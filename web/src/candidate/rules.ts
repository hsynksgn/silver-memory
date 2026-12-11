import type { ApplicationStatus, InterviewSession } from '../api/types'

/**
 * Aday tarafındaki düğmelerin görünürlük kuralları; backend durum makinesiyle aynı.
 * Backend yine de denetler: bu kurallar yalnızca işe yaramayacak düğmeyi göstermemek içindir.
 */

/** ApplicationStatusTransitions: aday PROCESSING, ANALYZED ve FAILED başvurusunu geri çekebilir. */
export function canWithdraw(status: ApplicationStatus): boolean {
  return status === 'PROCESSING' || status === 'ANALYZED' || status === 'FAILED'
}

/** ApplicationStatusTransitions.MAX_ANALYSIS_ATTEMPTS */
export const MAX_ANALYSIS_ATTEMPTS = 3

/** app.interview.max-sessions-per-application */
export const MAX_INTERVIEW_SESSIONS = 3

/** InterviewService.INTERVIEWABLE: analizi bitmiş ve geri çekilmemiş başvurular. */
export function isInterviewable(status: ApplicationStatus): boolean {
  return status === 'ANALYZED' || status === 'SHORTLISTED' || status === 'REJECTED'
}

/** Süresi dolmamış, devam eden oturum (süresi dolmuşu backend bir sonraki istekte kapatır). */
export function isActiveSession(session: InterviewSession, now = Date.now()): boolean {
  return (
    session.status === 'IN_PROGRESS' &&
    (session.expiresAt === null || new Date(session.expiresAt).getTime() > now)
  )
}

export type StartState =
  | { canStart: true; remaining: number }
  | { canStart: false; reason: 'not-analyzed' | 'in-progress' | 'limit'; activeSessionId?: number }

/** Yeni mülakat başlatılabilir mi; değilse neden. */
export function interviewStartState(
  status: ApplicationStatus,
  sessions: InterviewSession[],
  now = Date.now(),
): StartState {
  if (!isInterviewable(status)) return { canStart: false, reason: 'not-analyzed' }
  const active = sessions.find((session) => isActiveSession(session, now))
  if (active) return { canStart: false, reason: 'in-progress', activeSessionId: active.id }
  if (sessions.length >= MAX_INTERVIEW_SESSIONS) return { canStart: false, reason: 'limit' }
  return { canStart: true, remaining: MAX_INTERVIEW_SESSIONS - sessions.length }
}
