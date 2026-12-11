import { describe, expect, it } from 'vitest'
import type { InterviewTurn } from '../api/types'
import { testInterview } from '../test/fixtures'
import {
  answerDraft,
  applyAnswerResult,
  currentTurn,
  lastEvaluatedTurn,
  minutesLeft,
  secondsSince,
} from './interview'
import { canWithdraw, interviewStartState } from './rules'

const NOW = new Date('2026-12-10T10:00:00Z').getTime()

function turn(turnNumber: number, overrides: Partial<InterviewTurn> = {}): InterviewTurn {
  return {
    turnNumber,
    difficulty: 'MEDIUM',
    referencedCvProject: null,
    questionText: `Soru ${turnNumber}`,
    candidateAnswer: null,
    aiScore: null,
    feedback: null,
    askedAt: '2026-12-10T09:58:00Z',
    answeredAt: null,
    timeSpentSeconds: null,
    ...overrides,
  }
}

const answered = (n: number, score: number) => turn(n, { candidateAnswer: 'cevap', aiScore: score })

describe('aday kuralları (backend durum makinesiyle aynı)', () => {
  it('yalnızca karar verilmemiş başvuru geri çekilebilir', () => {
    expect(['PROCESSING', 'ANALYZED', 'FAILED'].every((s) => canWithdraw(s as never))).toBe(true)
    expect(['SHORTLISTED', 'REJECTED', 'WITHDRAWN'].some((s) => canWithdraw(s as never))).toBe(false)
  })

  it('mülakat: analiz bitmeli, devam eden oturum olmamalı, en fazla 3 oturum', () => {
    const active = testInterview({ id: 7, status: 'IN_PROGRESS', expiresAt: '2026-12-10T10:30:00Z' })
    const expiredButOpen = testInterview({ status: 'IN_PROGRESS', expiresAt: '2026-12-10T09:30:00Z' })
    const done = testInterview()

    expect(interviewStartState('PROCESSING', [], NOW)).toEqual({ canStart: false, reason: 'not-analyzed' })
    expect(interviewStartState('WITHDRAWN', [], NOW)).toEqual({ canStart: false, reason: 'not-analyzed' })
    expect(interviewStartState('REJECTED', [done], NOW)).toEqual({ canStart: true, remaining: 2 })
    expect(interviewStartState('ANALYZED', [active], NOW)).toEqual({
      canStart: false,
      reason: 'in-progress',
      activeSessionId: 7,
    })
    // Süresi dolmuş ama backend'in henüz kapatmadığı oturum engel değildir (başlatınca backend kapatır)
    expect(interviewStartState('SHORTLISTED', [expiredButOpen], NOW)).toEqual({
      canStart: true,
      remaining: 2,
    })
    expect(interviewStartState('ANALYZED', [done, done, expiredButOpen], NOW)).toEqual({
      canStart: false,
      reason: 'limit',
    })
  })
})

describe('mülakat oturumu', () => {
  it('cevap bekleyen tur ve son değerlendirilen tur bulunur', () => {
    const session = testInterview({
      status: 'IN_PROGRESS',
      turns: [answered(1, 70), answered(2, 85), turn(3)],
    })
    expect(currentTurn(session)?.turnNumber).toBe(3)
    expect(lastEvaluatedTurn(session)?.aiScore).toBe(85)
    expect(currentTurn({ ...session, status: 'COMPLETED' })).toBeNull()
    expect(lastEvaluatedTurn(testInterview({ turns: [turn(1)] }))).toBeNull()
  })

  it('cevap yanıtı önbellekteki oturuma işlenir; aynı tur iki kez eklenmez', () => {
    const session = testInterview({
      status: 'IN_PROGRESS',
      currentTurn: 1,
      overallScore: null,
      turns: [turn(1)],
    })
    const result = {
      evaluatedTurn: answered(1, 90),
      nextTurn: turn(2, { difficulty: 'HARD' as const }),
      sessionStatus: 'IN_PROGRESS' as const,
      nextDifficulty: 'HARD' as const,
      overallScore: null,
    }
    const next = applyAnswerResult(session, result)
    expect(next.turns.map((t) => [t.turnNumber, t.aiScore])).toEqual([
      [1, 90],
      [2, null],
    ])
    expect([next.currentTurn, next.currentDifficulty, next.status]).toEqual([2, 'HARD', 'IN_PROGRESS'])
    expect(applyAnswerResult(next, result).turns).toHaveLength(2)

    const last = applyAnswerResult(next, {
      evaluatedTurn: answered(2, 60),
      nextTurn: null,
      sessionStatus: 'COMPLETED',
      nextDifficulty: null,
      overallScore: 75,
    })
    expect([last.status, last.overallScore, last.currentTurn]).toEqual(['COMPLETED', 75, 2])
  })

  it('harcanan süre sorunun sorulduğu andan hesaplanır ve sınırlanır; kalan dakika yukarı yuvarlanır', () => {
    expect(secondsSince('2026-12-10T09:58:00Z', NOW)).toBe(120)
    expect(secondsSince('2026-12-10T10:05:00Z', NOW)).toBe(0) // saat farkı: negatif olmaz
    expect(secondsSince(null, NOW)).toBe(0)
    expect(minutesLeft('2026-12-10T10:00:30Z', NOW)).toBe(1)
    expect(minutesLeft('2026-12-10T09:59:00Z', NOW)).toBe(0)
    expect(minutesLeft(null, NOW)).toBeNull()
  })

  it('cevap taslağı oturum ve tur bazında saklanır, boşalınca silinir', () => {
    answerDraft.write(5, 2, 'yarım cevap')
    expect(answerDraft.read(5, 2)).toBe('yarım cevap')
    expect(answerDraft.read(5, 3)).toBe('')
    answerDraft.write(5, 2, '')
    expect(sessionStorage.getItem(answerDraft.key(5, 2))).toBeNull()
  })
})
