import { useId, type ReactNode } from 'react'

/**
 * Görselleştirme bileşenleri (ek kütüphane yok; düz SVG/HTML). Kurallar:
 * - Veriler tek ton mavi (`brand`); "eksik / boş" gibi vurgusuz kısımlar gri. Kategorik renk paleti kullanılmaz,
 *   böylece renk körlüğünde de okunur ve kimlik hiçbir zaman yalnızca renkle verilmez.
 * - Değerler metin token'larıyla yazılır (sayı hiçbir zaman çubuk renginde değil).
 * - Her grafiğin ekran okuyucu için bir tablo karşılığı vardır; çubuklar üzerine gelince/odaklanınca değeri gösterir.
 */

/**
 * Eşleşme halkası: 0–100 puanı azur degrade bir yay olarak gösterir, sayı ortadadır. Ürünün imza öğesi; açılışta bir kez
 * dolar (hareket azaltma tercihine uyulur). Puan yoksa (analiz bitmedi) boş halka ve tire.
 */
export function ScoreRing({
  value,
  size = 160,
  label,
  onDark = false,
}: {
  value: number | null
  size?: number
  /** Sayının altındaki kısa açıklama (ör. "uyum"). */
  label?: string
  /** Azur bant üzerinde: halka beyaz bir diskin içinde durur (bandın açık ucunda da okunsun diye). */
  onDark?: boolean
}) {
  const gradientId = useId()
  const stroke = Math.max(4, Math.round(size / 11))
  const radius = (size - stroke) / 2
  const length = 2 * Math.PI * radius
  const clamped = value === null ? 0 : Math.min(100, Math.max(0, value))
  const small = size < 72

  return (
    <div
      className={`relative inline-grid shrink-0 place-items-center ${onDark ? 'rounded-full bg-white shadow-[0_18px_40px_-16px_rgba(10,60,150,0.65)] ring-8 ring-white/25' : ''}`}
      style={{ width: size, height: size }}
    >
      <svg aria-hidden width={size} height={size} viewBox={`0 0 ${size} ${size}`} className="-rotate-90">
        <defs>
          <linearGradient id={gradientId} x1="0" y1="0" x2="1" y2="1">
            <stop offset="0%" stopColor="#1a73e8" />
            <stop offset="100%" stopColor="#4fb3ff" />
          </linearGradient>
        </defs>
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          strokeWidth={stroke}
          className="stroke-ice"
        />
        {value !== null && clamped > 0 && (
          <circle
            cx={size / 2}
            cy={size / 2}
            r={radius}
            fill="none"
            stroke={`url(#${gradientId})`}
            strokeWidth={stroke}
            strokeLinecap="round"
            strokeDasharray={length}
            strokeDashoffset={length * (1 - clamped / 100)}
            className="ring-draw"
            style={{ ['--ring-length' as string]: length }}
          />
        )}
      </svg>
      <span className="absolute inset-0 flex flex-col items-center justify-center">
        <span
          className="font-display font-bold leading-none text-ink"
          style={{ fontSize: small ? size * 0.34 : size * 0.3 }}
        >
          {value === null ? '—' : value}
        </span>
        {label && !small && <span className="mt-1 text-xs font-semibold text-ink-soft">{label}</span>}
      </span>
    </div>
  )
}

export interface Datum {
  label: string
  value: number
  /** Üzerine gelince değerin yanında gösterilen ek bilgi. */
  hint?: string
}

/**
 * Yatay çubuklar: satır adı solda, çubuk ortada, değer çubuğun ucunda. Büyüklük karşılaştırması için
 * (ör. başvuru durumları, benzerlik). `format` değeri yazıya çevirir (ör. yüzde).
 */
export function BarList({
  data,
  max,
  format = String,
  caption,
}: {
  data: Datum[]
  max?: number
  format?: (value: number) => string
  /** Grafiğin ne gösterdiği; tablo başlığı olarak ekran okuyucuya okunur. */
  caption: string
}) {
  const top = max ?? Math.max(1, ...data.map((d) => d.value))
  return (
    <figure>
      <ul aria-hidden className="space-y-3">
        {data.map((d) => (
          <li
            key={d.label}
            className="grid grid-cols-[minmax(6rem,9rem)_1fr_auto] items-center gap-3 text-sm"
          >
            <span className="truncate text-ink-soft" title={d.label}>
              {d.label}
            </span>
            <span
              className="h-2.5 overflow-hidden rounded-full bg-ice"
              title={d.hint ?? `${d.label}: ${format(d.value)}`}
            >
              <span
                className="block h-full rounded-full bg-gradient-to-r from-brand to-sky"
                style={{ width: `${(d.value / top) * 100}%` }}
              />
            </span>
            <span className="min-w-8 text-right font-semibold tabular-nums">{format(d.value)}</span>
          </li>
        ))}
      </ul>
      <DataTable caption={caption} data={data} format={format} />
    </figure>
  )
}

/**
 * Sütun grafiği (ör. puan dağılımı, mülakat tur puanları). Sütunlar ortak bir tabandan yükselir; değer sütunun
 * tepesinde, ad altında yazılır. Üzerine gelince veya klavyeyle odaklanınca ipucu gösterilir.
 */
export function ColumnChart({
  data,
  max,
  height = 160,
  format = String,
  caption,
}: {
  data: Datum[]
  max?: number
  height?: number
  format?: (value: number) => string
  caption: string
}) {
  const top = max ?? Math.max(1, ...data.map((d) => d.value))
  return (
    <figure>
      <div aria-hidden className="relative" style={{ height }}>
        {/* Arka plan çizgileri: tepe ve orta; sessiz kalır */}
        <div className="absolute inset-x-0 top-6 border-t border-rule" />
        <div className="absolute inset-x-0 border-t border-rule" style={{ top: 24 + (height - 24) / 2 }} />
        <div className="absolute inset-0 flex items-end justify-around gap-2 border-b border-rule">
          {data.map((d) => {
            const barHeight = Math.max(d.value > 0 ? 4 : 0, ((height - 24) * d.value) / top)
            return (
              <div
                key={d.label}
                className="group relative flex h-full flex-1 flex-col items-center justify-end"
              >
                <span className="mb-1 text-sm font-semibold tabular-nums text-ink">{format(d.value)}</span>
                <span
                  className="block w-6 rounded-t-[4px] bg-gradient-to-t from-brand to-sky transition-opacity group-hover:opacity-85"
                  style={{ height: barHeight }}
                />
                <span className="pointer-events-none absolute -top-2 z-10 hidden -translate-y-full whitespace-nowrap rounded-lg bg-ink px-2.5 py-1.5 text-xs text-white shadow-lg group-hover:block">
                  {d.hint ?? `${d.label}: ${format(d.value)}`}
                </span>
              </div>
            )
          })}
        </div>
      </div>
      <div aria-hidden className="mt-2 flex justify-around gap-2 text-xs text-ink-soft">
        {data.map((d) => (
          <span key={d.label} className="flex-1 text-center">
            {d.label}
          </span>
        ))}
      </div>
      <DataTable caption={caption} data={data} format={format} />
    </figure>
  )
}

/**
 * İki parçalı ince çubuk: eşleşen (mavi) ve eksik (gri) yetkinlik sayısı. Göstergeyi her zaman yazılı bir açıklama
 * izler ("4 yetkinlikten 3'ü"); renk tek başına anlam taşımaz.
 */
export function MatchBar({ matched, missing }: { matched: number; missing: number }) {
  const total = matched + missing
  if (total === 0) return null
  return (
    <div>
      <div aria-hidden className="flex h-2 gap-0.5 overflow-hidden rounded-full">
        {matched > 0 && <span className="rounded-full bg-brand" style={{ flexGrow: matched }} />}
        {missing > 0 && <span className="rounded-full bg-rule" style={{ flexGrow: missing }} />}
      </div>
      <p className="mt-2 flex flex-wrap gap-x-5 gap-y-1 text-sm text-ink-soft">
        <span className="inline-flex items-center gap-1.5">
          <span aria-hidden className="size-2.5 rounded-full bg-brand" />
          {matched} eşleşen
        </span>
        <span className="inline-flex items-center gap-1.5">
          <span aria-hidden className="size-2.5 rounded-full bg-rule" />
          {missing} eksik
        </span>
        <span className="sr-only">
          Aranan {total} yetkinlikten {matched} tanesi CV’de var.
        </span>
      </p>
    </div>
  )
}

/** Küçük sayı kutucuğu: etiket, değer ve isteğe bağlı açıklama. Koyu bant üzerinde de kullanılabilir. */
export function StatTile({
  label,
  value,
  note,
  onDark = false,
}: {
  label: string
  value: ReactNode
  note?: string
  onDark?: boolean
}) {
  return (
    <div
      className={`rounded-2xl px-5 py-4 ${onDark ? 'bg-white/20 text-white ring-1 ring-white/35 backdrop-blur-sm' : 'bg-sheet ring-1 ring-rule'}`}
    >
      <dt className={`text-sm font-medium ${onDark ? 'text-white/90' : 'text-ink-soft'}`}>{label}</dt>
      <dd className="mt-1 font-display text-3xl font-bold leading-none">{value}</dd>
      {note && <dd className={`mt-1.5 text-xs ${onDark ? 'text-white/85' : 'text-ink-faint'}`}>{note}</dd>}
    </div>
  )
}

/** Grafiğin ekran okuyucu karşılığı: görsel olarak gizli tablo. */
function DataTable({
  caption,
  data,
  format,
}: {
  caption: string
  data: Datum[]
  format: (value: number) => string
}) {
  return (
    <table className="sr-only">
      <caption>{caption}</caption>
      <tbody>
        {data.map((d) => (
          <tr key={d.label}>
            <th scope="row">{d.label}</th>
            <td>{format(d.value)}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}
