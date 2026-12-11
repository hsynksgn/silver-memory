import type { InterviewSession, InterviewTurn, SubmitAnswerResult } from '../api/types'

/** Backend: InterviewSession.TOTAL_TURNS */
export const TOTAL_TURNS = 5
/** Backend: SubmitAnswerRequest cevap sınırı */
export const MAX_ANSWER_LENGTH = 5000

/** Cevap bekleyen tur (oturum sürüyorsa). */
export function currentTurn(session: InterviewSession): InterviewTurn | null {
  if (session.status !== 'IN_PROGRESS') return null
  return session.turns.find((turn) => turn.candidateAnswer === null) ?? null
}

/** En son değerlendirilen tur: geri bildirim kartında gösterilir. */
export function lastEvaluatedTurn(session: InterviewSession): InterviewTurn | null {
  const evaluated = session.turns.filter((turn) => turn.aiScore !== null)
  return evaluated.length ? evaluated.reduce((a, b) => (a.turnNumber > b.turnNumber ? a : b)) : null
}

/**
 * Cevap yanıtını önbellekteki oturuma işler: değerlendirilen tur güncellenir, varsa sonraki soru eklenir.
 * Böylece ekran yeni soruyu ek bir istek beklemeden gösterir. Oturum sonu özeti için ayrıca yenilenir.
 */
export function applyAnswerResult(session: InterviewSession, result: SubmitAnswerResult): InterviewSession {
  const turns = session.turns.map((turn) =>
    turn.turnNumber === result.evaluatedTurn.turnNumber ? result.evaluatedTurn : turn,
  )
  if (result.nextTurn && !turns.some((turn) => turn.turnNumber === result.nextTurn!.turnNumber)) {
    turns.push(result.nextTurn)
  }
  return {
    ...session,
    turns,
    status: result.sessionStatus,
    currentTurn: result.nextTurn?.turnNumber ?? session.currentTurn,
    currentDifficulty: result.nextDifficulty ?? session.currentDifficulty,
    overallScore: result.overallScore ?? session.overallScore,
  }
}

/** Soruya harcanan süre: soru sunucuda sorulduğu andan itibaren (sayfa yenilense de doğru kalır). */
export function secondsSince(askedAt: string | null, now = Date.now()): number {
  if (!askedAt) return 0
  const seconds = Math.round((now - new Date(askedAt).getTime()) / 1000)
  return Math.min(Math.max(seconds, 0), 86_400)
}

/** Oturumun bitmesine kalan dakika (yukarı yuvarlanır); süre yoksa null. */
export function minutesLeft(expiresAt: string | null, now = Date.now()): number | null {
  if (!expiresAt) return null
  return Math.max(Math.ceil((new Date(expiresAt).getTime() - now) / 60_000), 0)
}

/**
 * Yazılan cevap taslağı sekme kapanana kadar saklanır: sayfa yanlışlıkla yenilenirse uzun cevap kaybolmaz.
 * sessionStorage kullanılır: taslak diğer sekmelere ve oturum kapandıktan sonrasına taşınmaz.
 */
export const answerDraft = {
  key: (sessionId: number, turnNumber: number) => `ai-hire.mulakat.${sessionId}.${turnNumber}`,
  read(sessionId: number, turnNumber: number): string {
    try {
      return sessionStorage.getItem(this.key(sessionId, turnNumber)) ?? ''
    } catch {
      return ''
    }
  },
  write(sessionId: number, turnNumber: number, value: string) {
    try {
      if (value) sessionStorage.setItem(this.key(sessionId, turnNumber), value)
      else sessionStorage.removeItem(this.key(sessionId, turnNumber))
    } catch {
      // Depolama kapalıysa (gizli mod) taslak saklanmaz; mülakat yine çalışır
    }
  },
}
