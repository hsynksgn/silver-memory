import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { isAxiosError } from 'axios'
import { useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react'
import { Link, useParams } from 'react-router'
import { fetchInterview, fetchMyApplication, shareInterview, submitAnswer } from '../../api/candidate'
import { getErrorMessage } from '../../api/errors'
import { queryKeys } from '../../api/queryKeys'
import type { DifficultyLevel, InterviewSession, InterviewTurn } from '../../api/types'
import {
  answerDraft,
  applyAnswerResult,
  currentTurn,
  lastEvaluatedTurn,
  MAX_ANSWER_LENGTH,
  minutesLeft,
  secondsSince,
  TOTAL_TURNS,
} from '../../candidate/interview'
import { InterviewReport } from '../../components/InterviewReport'
import { DIFFICULTY_LABEL } from '../../components/labels'
import { ErrorState, Loading } from '../../components/states'
import { Score } from '../../components/status'
import { buttonClass } from '../../components/styles'
import { ScoreRing } from '../../components/viz'
import { Alert, Button } from '../../components/ui'

/**
 * Tam ekran canlı teknik mülakat simülatörü (spesifikasyon Bölüm 9): tur göstergesi, zorluk rozeti, geri bildirim
 * kartları, oturum sonu raporu ve İK ile paylaşma. Menü çubuğu yoktur; aday soruya odaklanır.
 */
export function InterviewPage() {
  const sessionId = Number(useParams().sessionId)
  const session = useQuery({
    queryKey: queryKeys.interview(sessionId),
    queryFn: () => fetchInterview(sessionId),
  })
  const applicationId = session.data?.applicationId
  const application = useQuery({
    queryKey: queryKeys.application(applicationId ?? 0),
    queryFn: () => fetchMyApplication(applicationId!),
    enabled: applicationId !== undefined,
  })
  const now = useNow(15_000)

  const backTo = applicationId ? `/aday/basvurular/${applicationId}` : '/aday/basvurular'
  const left = session.data?.status === 'IN_PROGRESS' ? minutesLeft(session.data.expiresAt, now) : null

  return (
    // Tam ekran "sahne": azur zemin, soru büyük ve beyaz; cevap ve geri bildirim beyaz kartlarda
    <div className="stage-band min-h-dvh bg-fixed text-white">
      <header className="border-b border-white/20">
        <div className="mx-auto flex max-w-4xl flex-wrap items-center gap-x-6 gap-y-2 px-5 py-3.5 sm:px-8">
          <Link
            to={backTo}
            className="text-sm font-semibold text-white/90 underline-offset-4 hover:text-white hover:underline"
          >
            <span aria-hidden>‹ </span>Başvuruya dön
          </Link>
          <p className="min-w-0 flex-1 truncate font-display font-semibold">
            {application.data ? `${application.data.jobTitle}, mülakat simülasyonu` : 'Mülakat simülasyonu'}
          </p>
          {left !== null && left > 0 && (
            <p
              className={`rounded-full px-3 py-1 text-sm font-semibold tabular-nums ${left <= 5 ? 'bg-danger text-white' : 'bg-white/20 text-white'}`}
            >
              {left} dk kaldı
            </p>
          )}
        </div>
      </header>
      <main id="icerik" className="mx-auto max-w-4xl px-5 py-10 sm:px-8">
        {session.isPending ? (
          <Card>
            <Loading label="Mülakat yükleniyor" />
          </Card>
        ) : session.isError ? (
          <ErrorState error={session.error} onRetry={() => session.refetch()} />
        ) : session.data.status === 'COMPLETED' ? (
          <FinalReport session={session.data} />
        ) : session.data.status === 'EXPIRED' || left === 0 ? (
          <Expired backTo={backTo} />
        ) : (
          <Live session={session.data} />
        )}
      </main>
    </div>
  )
}

/** Belirli aralıkla güncellenen "şimdi": geri sayım ve süre dolumu için. */
function useNow(intervalMs: number): number {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), intervalMs)
    return () => clearInterval(timer)
  }, [intervalMs])
  return now
}

/** Koyu sahne üzerindeki beyaz kart. */
function Card({ children, className = '' }: { children: ReactNode; className?: string }) {
  return (
    <div
      className={`rounded-3xl bg-white p-6 text-ink shadow-[0_30px_60px_-30px_rgba(8,50,130,0.6)] sm:p-8 ${className}`}
    >
      {children}
    </div>
  )
}

function Expired({ backTo }: { backTo: string }) {
  return (
    <Card className="max-w-2xl">
      <h1 className="text-3xl font-bold">Oturumun süresi doldu</h1>
      <p className="mt-3 text-ink-soft">
        Mülakat oturumu 60 dakika açık kalır. Hakkın varsa başvuru sayfasından yeni bir oturum
        başlatabilirsin.
      </p>
      <Link to={backTo} className={buttonClass('primary', 'mt-6')}>
        Başvuruya dön
      </Link>
    </Card>
  )
}

function Live({ session }: { session: InterviewSession }) {
  const turn = currentTurn(session)
  const evaluated = lastEvaluatedTurn(session)
  const feedbackRef = useRef<HTMLHeadingElement>(null)

  if (!turn) {
    // Son cevap işlendi, oturum özeti hazırlanıyor (yanıt geldiğinde sorgu yenilenir)
    return (
      <Card>
        <Loading label="Rapor hazırlanıyor" />
      </Card>
    )
  }

  return (
    <div>
      <TurnProgress session={session} current={turn.turnNumber} />
      {evaluated && (
        <FeedbackCard
          turn={evaluated}
          nextDifficulty={turn.difficulty}
          headingRef={feedbackRef}
          className="mt-8"
        />
      )}
      <QuestionCard turn={turn} />
      <AnswerForm
        key={turn.turnNumber}
        session={session}
        turn={turn}
        onAnswered={() => {
          // Yeni soru gelince odak geri bildirime: ekran okuyucu önce önceki cevabın sonucunu okur
          requestAnimationFrame(() => feedbackRef.current?.focus())
        }}
      />
    </div>
  )
}

/** 5 turluk ilerleme: cevaplanan turların puanı, şimdiki tur vurgulu. */
function TurnProgress({ session, current }: { session: InterviewSession; current: number }) {
  return (
    <div>
      <p className="font-display text-lg font-semibold">
        Soru {current} / {TOTAL_TURNS}
      </p>
      <ol aria-label="Turlar" className="mt-3 grid grid-cols-5 gap-2">
        {Array.from({ length: TOTAL_TURNS }, (_, index) => {
          const number = index + 1
          const turn = session.turns.find((t) => t.turnNumber === number)
          const state =
            turn?.aiScore !== null && turn?.aiScore !== undefined
              ? 'done'
              : number === current
                ? 'now'
                : 'next'
          return (
            <li key={number} aria-current={state === 'now' ? 'step' : undefined}>
              <span
                aria-hidden
                className={`block h-2 rounded-full ${state === 'done' ? 'bg-sky' : state === 'now' ? 'bg-white' : 'bg-white/20'}`}
              />
              <span className="mt-1.5 block text-xs text-white/90 tabular-nums">
                {state === 'done' ? `${turn!.aiScore} puan` : state === 'now' ? 'Şimdi' : `${number}. soru`}
              </span>
            </li>
          )
        })}
      </ol>
    </div>
  )
}

const DIFFICULTY_STEP: Record<DifficultyLevel, number> = { EASY: 1, MEDIUM: 2, HARD: 3 }

/** Zorluk rozeti: ad + üç basamaklı gösterge. */
function DifficultyBadge({ level }: { level: DifficultyLevel }) {
  const step = DIFFICULTY_STEP[level]
  return (
    <span className="inline-flex items-center gap-2 rounded-full border border-white/30 bg-white/10 px-2.5 py-0.5 text-xs font-semibold text-white">
      <span aria-hidden className="flex items-end gap-0.5">
        {[1, 2, 3].map((bar) => (
          <span
            key={bar}
            className={`w-1 rounded-sm ${bar <= step ? 'bg-white' : 'bg-white/25'}`}
            style={{ height: `${4 + bar * 3}px` }}
          />
        ))}
      </span>
      {DIFFICULTY_LABEL[level]}
    </span>
  )
}

function FeedbackCard({
  turn,
  nextDifficulty,
  headingRef,
  className = '',
}: {
  turn: InterviewTurn
  nextDifficulty: DifficultyLevel
  headingRef: React.RefObject<HTMLHeadingElement | null>
  className?: string
}) {
  const change = DIFFICULTY_STEP[nextDifficulty] - DIFFICULTY_STEP[turn.difficulty]
  return (
    <section
      aria-labelledby="geri-bildirim"
      className={`rounded-3xl bg-white p-6 text-ink shadow-[0_30px_60px_-30px_rgba(8,50,130,0.6)] ${className}`}
    >
      <div className="flex flex-wrap items-start gap-x-6 gap-y-3">
        <Score value={turn.aiScore} />
        <div className="min-w-0 flex-1">
          <h2
            id="geri-bildirim"
            ref={headingRef}
            tabIndex={-1}
            className="text-lg font-bold focus:outline-none"
          >
            {turn.turnNumber}. cevabın değerlendirildi
          </h2>
          <p className="text-sm text-ink-soft">
            {change > 0
              ? 'İyi gidiyorsun: sıradaki soru bir kademe zor.'
              : change < 0
                ? 'Sıradaki soru bir kademe daha kolay.'
                : 'Sıradaki soru aynı zorlukta.'}
          </p>
        </div>
      </div>
      {turn.feedback && (
        <div className="mt-4 grid gap-4 text-sm leading-relaxed sm:grid-cols-2">
          <FeedbackList title="İyi yakaladıkların" items={turn.feedback.correctPoints} />
          <FeedbackList title="Eksik kalanlar" items={turn.feedback.missedConcepts} />
          {turn.feedback.idealApproach && (
            <div className="sm:col-span-2">
              <h3 className="font-semibold">Daha güçlü bir cevap</h3>
              <p className="mt-1 text-ink-soft">{turn.feedback.idealApproach}</p>
            </div>
          )}
        </div>
      )}
    </section>
  )
}

function FeedbackList({ title, items }: { title: string; items: string[] | null }) {
  if (!items || items.length === 0) return null
  return (
    <div>
      <h3 className="font-semibold">{title}</h3>
      <ul className="mt-1 list-disc space-y-1 pl-5 text-ink-soft">
        {items.map((item) => (
          <li key={item}>{item}</li>
        ))}
      </ul>
    </div>
  )
}

function QuestionCard({ turn }: { turn: InterviewTurn }) {
  return (
    <section aria-labelledby="soru" className="mt-12">
      <div className="flex flex-wrap items-center gap-3">
        <h2 id="soru" className="text-sm font-semibold text-white/90">
          {turn.turnNumber}. soru
        </h2>
        <DifficultyBadge level={turn.difficulty} />
      </div>
      <p className="rise mt-4 font-display text-3xl font-semibold leading-tight sm:text-4xl">
        {turn.questionText}
      </p>
      {turn.referencedCvProject && (
        <p className="mt-3 text-sm text-white/90">CV’ndeki şu projeden: {turn.referencedCvProject}</p>
      )}
    </section>
  )
}

function AnswerForm({
  session,
  turn,
  onAnswered,
}: {
  session: InterviewSession
  turn: InterviewTurn
  onAnswered: () => void
}) {
  const queryClient = useQueryClient()
  const [answer, setAnswer] = useState(() => answerDraft.read(session.id, turn.turnNumber))
  const [error, setError] = useState<string>()
  const submit = useMutation({
    mutationFn: (text: string) =>
      submitAnswer(session.id, {
        turnNumber: turn.turnNumber,
        answer: text,
        timeSpentSeconds: secondsSince(turn.askedAt),
      }),
    onSuccess: (result) => {
      answerDraft.write(session.id, turn.turnNumber, '')
      queryClient.setQueryData<InterviewSession>(queryKeys.interview(session.id), (current) =>
        current ? applyAnswerResult(current, result) : current,
      )
      if (result.sessionStatus === 'COMPLETED') {
        // Oturum özeti (summaryFeedback) yanıtta yok; rapor için oturum yeniden okunur
        void queryClient.invalidateQueries({ queryKey: queryKeys.interview(session.id) })
      }
      void queryClient.invalidateQueries({ queryKey: queryKeys.applicationInterviews(session.applicationId) })
      onAnswered()
    },
    onError: (err) => {
      // 409: tur başka sekmede cevaplandı, oturum tamamlandı ya da süresi doldu; güncel hâli göster
      if (isAxiosError(err) && err.response?.status === 409) {
        void queryClient.invalidateQueries({ queryKey: queryKeys.interview(session.id) })
      }
    },
  })

  const send = (event?: FormEvent) => {
    event?.preventDefault()
    const text = answer.trim()
    if (!text) {
      setError('Cevap boş olamaz')
      return
    }
    submit.mutate(text)
  }

  return (
    <form
      noValidate
      onSubmit={send}
      className="mt-8 rounded-3xl bg-white p-6 text-ink shadow-[0_30px_60px_-30px_rgba(8,50,130,0.6)] sm:p-8"
    >
      <label htmlFor="cevap" className="mb-1.5 block text-sm font-semibold">
        Cevabın
      </label>
      <textarea
        id="cevap"
        rows={9}
        maxLength={MAX_ANSWER_LENGTH}
        value={answer}
        disabled={submit.isPending}
        onChange={(event) => {
          setAnswer(event.target.value)
          setError(undefined)
          answerDraft.write(session.id, turn.turnNumber, event.target.value)
        }}
        onKeyDown={(event) => {
          if (event.key === 'Enter' && (event.ctrlKey || event.metaKey)) send()
        }}
        aria-invalid={error ? true : undefined}
        aria-describedby="cevap-ipucu"
        className={`w-full rounded-2xl border bg-paper px-4 py-3 leading-relaxed focus:border-brand focus:bg-sheet focus:outline-none focus:ring-4 focus:ring-brand/15 disabled:opacity-70 ${
          error ? 'border-danger' : 'border-rule'
        }`}
      />
      <div className="mt-1.5 flex flex-wrap justify-between gap-2 text-sm text-ink-soft">
        <p id="cevap-ipucu">
          {error ? (
            <span className="text-danger">{error}</span>
          ) : (
            'Düşünce sürecini anlat; kısa kod parçaları da yazabilirsin. Ctrl+Enter ile gönder.'
          )}
        </p>
        <p className="tabular-nums">
          {answer.length} / {MAX_ANSWER_LENGTH}
        </p>
      </div>
      {submit.isError && (
        <div className="mt-4">
          <Alert tone="danger">{getErrorMessage(submit.error)}</Alert>
        </div>
      )}
      <div className="mt-5 flex flex-wrap items-center gap-4">
        <Button type="submit" busy={submit.isPending}>
          {turn.turnNumber === TOTAL_TURNS ? 'Cevabı gönder ve bitir' : 'Cevabı gönder'}
        </Button>
        {submit.isPending && (
          <p role="status" className="text-sm text-ink-soft">
            {turn.turnNumber === TOTAL_TURNS
              ? 'Cevabın ve mülakatın tamamı değerlendiriliyor…'
              : 'Cevabın değerlendiriliyor, sıradaki soru hazırlanıyor…'}
          </p>
        )}
      </div>
    </form>
  )
}

/** Oturum sonu raporu ve İK ile paylaşma. Paylaşılmayan rapor İK'ya hiç görünmez. */
function FinalReport({ session }: { session: InterviewSession }) {
  const queryClient = useQueryClient()
  const share = useMutation({
    mutationFn: (shared: boolean) => shareInterview(session.id, shared),
    onSuccess: (updated) => {
      queryClient.setQueryData(queryKeys.interview(session.id), updated)
      void queryClient.invalidateQueries({ queryKey: queryKeys.applicationInterviews(session.applicationId) })
    },
  })

  return (
    <section aria-labelledby="rapor">
      <div className="flex flex-wrap items-center gap-x-10 gap-y-6">
        <ScoreRing value={session.overallScore} size={176} label="genel puan" onDark />
        <div className="min-w-0 flex-1 basis-72">
          <h1 id="rapor" className="text-4xl font-bold sm:text-5xl">
            Mülakat raporu
          </h1>
          <p className="mt-3 max-w-prose text-lg leading-relaxed text-white/90">
            {session.summaryFeedback ?? 'Beş sorunun ortalamasına göre genel puanın.'}
          </p>
        </div>
      </div>

      <div className="mt-10 rounded-3xl bg-white p-6 text-ink shadow-[0_30px_60px_-30px_rgba(8,50,130,0.6)] sm:p-8">
        <h2 className="font-semibold">
          {session.sharedWithRecruiter ? 'Rapor İK ile paylaşıldı' : 'Raporu İK ile paylaş'}
        </h2>
        <p className="mt-1 max-w-prose text-sm text-ink-soft">
          {session.sharedWithRecruiter
            ? 'İlanı açan İK uzmanı bu raporu başvurunun yanında görüyor. İstediğin zaman paylaşımı kaldırabilirsin.'
            : 'Paylaşırsan ilanı açan İK uzmanı soruları, cevaplarını ve puanlarını görür. Paylaşmazsan rapor yalnızca sende kalır.'}
        </p>
        {share.isError && (
          <div className="mt-3">
            <Alert tone="danger">{getErrorMessage(share.error)}</Alert>
          </div>
        )}
        <Button
          className="mt-4"
          variant={session.sharedWithRecruiter ? 'secondary' : 'primary'}
          busy={share.isPending}
          onClick={() => share.mutate(!session.sharedWithRecruiter)}
        >
          {session.sharedWithRecruiter ? 'Paylaşımı kaldır' : 'İK ile paylaş'}
        </Button>
      </div>

      <Card className="mt-6">
        <h2 className="text-xl font-bold">Sorular ve cevapların</h2>
        <div className="mt-4">
          <InterviewReport session={session} showSummary={false} />
        </div>
      </Card>
      <p className="mt-10 pb-6">
        <Link
          to={`/aday/basvurular/${session.applicationId}`}
          className="font-semibold text-white underline underline-offset-4"
        >
          Başvuruya dön
        </Link>
      </p>
    </section>
  )
}
