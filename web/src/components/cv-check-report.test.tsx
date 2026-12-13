import { render, screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import type { CvCheckReport } from '../api/types'
import { CvCheckReportView } from './CvCheckReport'

const report: CvCheckReport = {
  verdict: 'Backend şartlarının çoğunu karşılıyorsun; Docker deneyimini görünür kılmalısın.',
  summary: 'Java ve Spring Boot güçlü; kapsayıcı ve bulut tarafı zayıf görünüyor.',
  matchScore: 72,
  scoreBreakdown: [
    { category: 'TECHNICAL_SKILLS', score: 80, comment: 'Java ve Spring güçlü.' },
    { category: 'EXPERIENCE', score: 65, comment: 'Bir yıllık staj.' },
    { category: 'EDUCATION', score: 90, comment: 'Bilgisayar mühendisliği.' },
    { category: 'PROJECTS', score: 55, comment: 'Projeler kısa anlatılmış.' },
  ],
  requirements: [
    {
      requirement: 'Java 17+ ile REST API geliştirme',
      importance: 'REQUIRED',
      status: 'MET',
      evidence: 'Spring Boot ile REST API geliştirdim',
      note: '',
    },
    {
      requirement: 'Docker ile kapsayıcı yönetimi',
      importance: 'REQUIRED',
      status: 'PARTIAL',
      evidence: '',
      note: 'Docker yalnızca beceriler listesinde geçiyor.',
    },
    {
      requirement: 'AWS deneyimi',
      importance: 'PREFERRED',
      status: 'MISSING',
      evidence: '',
      note: '',
    },
  ],
  improvements: [
    {
      priority: 'HIGH',
      title: 'Docker kullanımını bir projede göster',
      detail: 'Şart zorunlu; CV’de somut kullanım yok.',
      before: 'Beceriler: Java, Docker',
      after: 'Sipariş servisini Docker Compose ile [%X] daha hızlı ayağa kaldırdım.',
    },
    {
      priority: 'LOW',
      title: 'Özet bölümü ekle',
      detail: 'CV doğrudan deneyimle başlıyor.',
      before: '',
      after: 'Spring Boot ile REST API geliştiren yazılım mühendisi adayı.',
    },
  ],
  interviewQuestions: ['Spring Boot projende kimlik doğrulamayı nasıl kurdun?'],
  ats: {
    score: 81,
    keywordCoverage: 75,
    keywords: [
      { term: 'Java', importance: 'REQUIRED', found: true },
      { term: 'Kubernetes', importance: 'PREFERRED', found: false },
    ],
    checks: [
      { key: 'PAGE_COUNT', label: 'Uzunluk', passed: true, detail: '1 sayfa; ideal uzunluk.' },
      {
        key: 'IMAGES',
        label: 'Görsel',
        passed: false,
        detail: 'Sayfalarda görsel var; ATS görseldeki metni okuyamaz.',
      },
    ],
    contentIssues: [{ issue: 'Tarih biçimleri tutarsız.', suggestion: 'Hepsini AA/YYYY yaz.' }],
  },
}

describe('CvCheckReportView', () => {
  it('beş bölüm başlığını ve hükmü gösterir', () => {
    render(<CvCheckReportView report={report} />)
    for (const title of [
      'Genel tablo',
      'İlanın şartları',
      'ATS uygunluğu',
      'Yapılacaklar',
      'Mülakatta sorulabilecekler',
    ]) {
      expect(screen.getByRole('heading', { name: title })).toBeInTheDocument()
    }
    expect(screen.getByText(report.verdict)).toBeInTheDocument()
  })

  it('uyum ve ATS puanını ekran okuyucuya okur', () => {
    render(<CvCheckReportView report={report} />)
    expect(screen.getByRole('img', { name: 'Uyum puanı: 100 üzerinden 72' })).toBeInTheDocument()
    expect(screen.getByRole('img', { name: 'ATS puanı: 100 üzerinden 81' })).toBeInTheDocument()
  })

  it('şart durumlarını ve önemini metinle yazar', () => {
    render(<CvCheckReportView report={report} />)
    const table = screen.getByRole('list', { name: 'İlanın şartları' })
    expect(within(table).getByText('Karşılanıyor')).toBeInTheDocument()
    expect(within(table).getByText('Kısmen')).toBeInTheDocument()
    expect(within(table).getByText('Eksik')).toBeInTheDocument()
    expect(within(table).getAllByText('Zorunlu')).toHaveLength(2)
    expect(within(table).getByText('Tercih')).toBeInTheDocument()
    expect(within(table).getByText(/Spring Boot ile REST API geliştirdim/)).toBeInTheDocument()
  })

  it('bulunamayan anahtar kelimeyi "CV’de yok" etiketiyle, kalan kontrolün ayrıntısını gösterir', () => {
    render(<CvCheckReportView report={report} />)
    expect(screen.getByText('Kubernetes').closest('li')).toHaveAccessibleName(/Kubernetes.*CV’de yok/)
    expect(screen.getByText('Java').closest('li')).toHaveAccessibleName(/Java.*CV’de var/)
    expect(screen.getByText('Sayfalarda görsel var; ATS görseldeki metni okuyamaz.')).toBeInTheDocument()
    expect(
      screen.getByText('Nasıl hesaplandı: anahtar kelime kapsamı %60, biçim kontrolleri %40.'),
    ).toBeInTheDocument()
    expect(screen.getByText('Tarih biçimleri tutarsız.')).toBeInTheDocument()
  })

  it('öncesi boş öneride yalnızca "Öneri:" satırı vardır; eylemler render edilir', () => {
    render(<CvCheckReportView report={report} actions={<button type="button">Bu CV ile başvur</button>} />)
    const items = screen.getAllByRole('listitem').filter((li) => li.dataset.improvement !== undefined)
    expect(items).toHaveLength(2)
    expect(within(items[0]).getByText('Önce:')).toBeInTheDocument()
    expect(within(items[0]).getByText('Yüksek')).toBeInTheDocument()
    expect(within(items[1]).queryByText('Önce:')).not.toBeInTheDocument()
    expect(within(items[1]).getByText('Öneri:')).toBeInTheDocument()
    expect(within(items[1]).getByText('Düşük')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Bu CV ile başvur' })).toBeInTheDocument()
  })

  it('after metni boş öneride "Öneri:/Sonra:" kutusu gösterilmez', () => {
    const blankAfter: CvCheckReport = {
      ...report,
      improvements: [
        { ...report.improvements[0], after: '  ' },
        { ...report.improvements[1], after: '' },
      ],
    }
    render(<CvCheckReportView report={blankAfter} />)
    const items = screen.getAllByRole('listitem').filter((li) => li.dataset.improvement !== undefined)
    expect(items).toHaveLength(2)
    expect(within(items[0]).getByText('Önce:')).toBeInTheDocument()
    expect(within(items[0]).queryByText('Sonra:')).not.toBeInTheDocument()
    expect(within(items[1]).queryByText('Öneri:')).not.toBeInTheDocument()
  })

  it('kategori puanlarını Türkçe adlarıyla gösterir', () => {
    render(<CvCheckReportView report={report} />)
    for (const name of ['Teknik yetkinlik', 'Deneyim', 'Eğitim', 'Projeler']) {
      expect(screen.getAllByText(name).length).toBeGreaterThan(0)
    }
  })
})
