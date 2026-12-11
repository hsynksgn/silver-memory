/**
 * Adres satırından okunan değerlerin doğrulanması. Adres elle değiştirilebilir veya eski bir bağlantıdan gelebilir;
 * geçersiz değer backend'e gönderilip 400 hatası göstermek yerine sessizce varsayılana döner.
 */

/** Değer izin verilenlerden biriyse onu, değilse `undefined` döndürür. */
export function pickAllowed<T extends string>(value: string | null, allowed: readonly T[]): T | undefined {
  return allowed.find((item) => item === value)
}

/** Sayfa numarası: negatif olmayan tam sayı, değilse ilk sayfa (0). */
export function readPage(value: string | null): number {
  const page = Number(value)
  return value !== null && Number.isInteger(page) && page >= 0 ? page : 0
}
