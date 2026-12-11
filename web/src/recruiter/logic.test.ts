import { describe, expect, it } from 'vitest'
import { testComparison } from '../test/fixtures'
import { addSkills, validateJob } from './jobValidation'
import { extraMatchedSkills, matchedCount, skillCell } from './skillMatrix'
import { pickAllowed, readPage } from '../components/searchParams'
import { availableDecisions } from './useDecision'

describe('ilan formu kuralları', () => {
  const valid = {
    title: 'Backend Geliştirici',
    companyName: 'Örnek',
    description: 'Açıklama',
    requiredSkills: ['Java'],
    minExperienceYears: 2,
  }

  it('geçerli ilan hata vermez; eksik/aralık dışı alanlar backend mesajlarıyla reddedilir', () => {
    expect(validateJob(valid)).toEqual({})
    expect(validateJob({ ...valid, requiredSkills: [] }).requiredSkills).toBe(
      'En az bir yetkinlik girilmelidir',
    )
    expect(validateJob({ ...valid, minExperienceYears: Number.NaN }).minExperienceYears).toBe(
      'Minimum deneyim yılı girilmelidir',
    )
    expect(validateJob({ ...valid, minExperienceYears: 41 }).minExperienceYears).toBe(
      'Deneyim yılı en fazla 40 olabilir',
    )
    expect(validateJob({ ...valid, minExperienceYears: 1.5 }).minExperienceYears).toBe(
      'Deneyim yılı tam sayı olmalıdır',
    )
    expect(validateJob({ ...valid, title: '  ' }).title).toBe('Pozisyon başlığı boş olamaz')
  })

  it('yetkinlik ekleme: virgülle çoklu, boşluk kırpma, Türkçe büyük/küçük harfe duyarsız tekrar engeli', () => {
    expect(addSkills(['Java'], ' Spring Boot , java,  ,İş Analizi')).toEqual({
      skills: ['Java', 'Spring Boot', 'İş Analizi'],
    })
    expect(addSkills(['İş analizi'], 'iş Analizi').skills).toEqual(['İş analizi'])
  })

  it('yetkinlik ekleme: 50 karakteri aşan değer ve 30 sınırı hata verir', () => {
    expect(addSkills([], 'x'.repeat(51)).error).toBe('Yetkinlik en fazla 50 karakter olabilir')
    const thirty = Array.from({ length: 30 }, (_, i) => `beceri-${i}`)
    expect(addSkills(thirty, 'yeni')).toEqual({ skills: thirty, error: 'En fazla 30 yetkinlik girilebilir' })
  })
})

describe('karşılaştırma matrisi', () => {
  const candidate = testComparison({
    matchedSkills: ['java', 'Spring  Boot', 'Docker'],
    missingSkills: ['Kubernetes'],
  })

  it('yetkinlik adları büyük/küçük harf ve boşluk farkı gözetmeden eşleşir', () => {
    expect(skillCell(candidate, 'Java')).toBe('matched')
    expect(skillCell(candidate, 'Spring Boot')).toBe('matched')
    expect(skillCell(candidate, 'Kubernetes')).toBe('missing')
    expect(skillCell(candidate, 'PostgreSQL')).toBe('unknown')
  })

  it('kısmi eşleşme yapılmaz: Java, JavaScript sayılmaz', () => {
    expect(skillCell(testComparison({ matchedSkills: ['JavaScript'], missingSkills: [] }), 'Java')).toBe(
      'unknown',
    )
  })

  it('ilanda olmayan eşleşenleri ve eşleşen sayısını hesaplar; analiz listesi boşsa hata vermez', () => {
    const required = ['Java', 'Spring Boot', 'PostgreSQL', 'Kubernetes']
    expect(extraMatchedSkills(candidate, required)).toEqual(['Docker'])
    expect(matchedCount(candidate, required)).toBe(2)
    expect(matchedCount(testComparison({ matchedSkills: null, missingSkills: null }), required)).toBe(0)
  })
})

describe('karar düğmeleri', () => {
  it('backend durum makinesindeki İK geçişleriyle aynı', () => {
    expect(availableDecisions('ANALYZED')).toEqual(['SHORTLISTED', 'REJECTED'])
    expect(availableDecisions('SHORTLISTED')).toEqual(['REJECTED'])
    expect(availableDecisions('REJECTED')).toEqual(['SHORTLISTED'])
    expect(availableDecisions('PROCESSING')).toEqual([])
    expect(availableDecisions('FAILED')).toEqual([])
    expect(availableDecisions('WITHDRAWN')).toEqual([])
  })
})

describe('adres satırı değerleri', () => {
  it('yalnızca izin verilen değerler ve geçerli sayfa numaraları kabul edilir', () => {
    expect(pickAllowed('SHORTLISTED', ['ANALYZED', 'SHORTLISTED'])).toBe('SHORTLISTED')
    expect(pickAllowed('foo', ['ANALYZED'])).toBeUndefined()
    expect(pickAllowed(null, ['ANALYZED'])).toBeUndefined()
    expect([
      readPage('2'),
      readPage(null),
      readPage('-1'),
      readPage('1.5'),
      readPage('abc'),
      readPage(''),
    ]).toEqual([2, 0, 0, 0, 0, 0])
  })
})
