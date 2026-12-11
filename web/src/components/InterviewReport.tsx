import type { InterviewSession } from '../api/types'
import { formatDateTime } from './format'
import { DIFFICULTY_LABEL } from './labels'
import { Score } from './status'
import { ColumnChart } from './viz'

/**
 * Adayın İK ile paylaştığı mülakat oturumu: genel puan, özet ve her tur (soru, cevap, puan, geri bildirim).
 * Turlar varsayılan kapalıdır; İK önce özete bakar, gerekirse ayrıntıyı açar.
 */
export function InterviewReport({
  session,
  showSummary = true,
}: {
  session: InterviewSession
  /** Özet satırı (puan, tarih, değerlendirme); sayfa bunları zaten büyük gösteriyorsa kapatılır. */
  showSummary?: boolean
}) {
  return (
    <article className="border-t border-rule pt-5">
      {showSummary && (
        <div className="flex flex-wrap items-start gap-x-8 gap-y-3">
          <Score value={session.overallScore} />
          <div className="min-w-0 flex-1">
            <p className="font-semibold">
              {formatDateTime(session.completedAt ?? session.startedAt)} tarihli mülakat
            </p>
            {session.summaryFeedback && (
              <p className="mt-1 max-w-prose text-ink-soft">{session.summaryFeedback}</p>
            )}
          </div>
        </div>
      )}
      <TurnScores session={session} />
      <ol className="mt-6 space-y-2">
        {session.turns.map((turn) => (
          <li key={turn.turnNumber}>
            <details className="rounded-xl bg-paper px-4 py-3 ring-1 ring-rule open:bg-sheet">
              <summary className="cursor-pointer">
                <span className="font-semibold">
                  {turn.turnNumber}. soru ({DIFFICULTY_LABEL[turn.difficulty]})
                </span>
                {turn.aiScore !== null && <span className="ml-2 text-ink-soft">{turn.aiScore} puan</span>}
              </summary>
              <div className="mt-3 space-y-3 text-sm leading-relaxed">
                <p>{turn.questionText}</p>
                {turn.referencedCvProject && (
                  <p className="text-ink-soft">CV’deki şu projeye dayanıyor: {turn.referencedCvProject}</p>
                )}
                <div>
                  <p className="font-semibold">Adayın cevabı</p>
                  <p className="whitespace-pre-line text-ink-soft">
                    {turn.candidateAnswer ?? 'Cevaplanmadı'}
                  </p>
                </div>
                {turn.feedback && (
                  <div className="grid gap-3 sm:grid-cols-2">
                    <FeedbackList title="Doğru noktalar" items={turn.feedback.correctPoints} />
                    <FeedbackList title="Eksik kavramlar" items={turn.feedback.missedConcepts} />
                    {turn.feedback.idealApproach && (
                      <div className="sm:col-span-2">
                        <p className="font-semibold">İdeal yaklaşım</p>
                        <p className="text-ink-soft">{turn.feedback.idealApproach}</p>
                      </div>
                    )}
                  </div>
                )}
              </div>
            </details>
          </li>
        ))}
      </ol>
    </article>
  )
}

/**
 * Turların puanı sütun grafiğinde: zorluk değişimiyle birlikte nerede güçlü, nerede zayıf olduğunu bir bakışta
 * gösterir. Puanlanmış tur yoksa çizilmez.
 */
function TurnScores({ session }: { session: InterviewSession }) {
  const scored = session.turns.filter((turn) => turn.aiScore !== null)
  if (scored.length === 0) return null
  return (
    <div className="mt-6">
      <h3 className="text-sm font-semibold text-ink-soft">Soru başına puan</h3>
      <div className="mt-3">
        <ColumnChart
          caption="Soru başına puan"
          max={100}
          height={150}
          data={scored.map((turn) => ({
            label: `${turn.turnNumber}. soru`,
            value: turn.aiScore!,
            hint: `${turn.turnNumber}. soru (${DIFFICULTY_LABEL[turn.difficulty]}): ${turn.aiScore} puan`,
          }))}
        />
      </div>
    </div>
  )
}

function FeedbackList({ title, items }: { title: string; items: string[] | null }) {
  if (!items || items.length === 0) return null
  return (
    <div>
      <p className="font-semibold">{title}</p>
      <ul className="list-disc pl-5 text-ink-soft">
        {items.map((item) => (
          <li key={item}>{item}</li>
        ))}
      </ul>
    </div>
  )
}
