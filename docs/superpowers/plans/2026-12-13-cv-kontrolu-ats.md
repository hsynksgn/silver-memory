# CV kontrolü ve ATS raporu — uygulama planı

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Aday, başvurmadan önce PDF CV'sini bir ilana (ya da yapıştırılan ilan metnine) göre kontrol ettirip uyum + ATS
raporu alır; rapordan aynı dosyayla başvurabilir.

**Architecture:** Yeni uç `POST /api/applications/cv-check` (eski `quick-analyze` kaldırılır). İçerik değerlendirmesi
Gemini'den yeni bir yapılandırılmış şemayla gelir (`CvCheckAiResult`); ATS'nin ölçülebilen kısmı (biçim kontrolleri,
anahtar kelimelerin CV'de birebir aranması, ATS puanı) sunucuda `AtsInspector` ile hesaplanır; ikisi `CvCheckReport`
olarak döner, hiçbir şey kaydedilmez. Web'de ortak rapor bileşeni ilan sayfasında ve "CV kontrolü" sayfasında; mobilde
ilan ekranından açılan rapor ekranı.

**Tech Stack:** Spring Boot 4 / Java 21 / PDFBox / Jackson 3 · React 19 + TanStack Query + Vitest · Flutter 3.41 + dio.

**Spec:** `docs/superpowers/specs/2026-12-13-cv-kontrolu-ats-design.md`

## Global Constraints

- CLAUDE.md kuralları geçerli: her sınıf/public metotta Türkçe Javadoc; kullanıcı metinleri Türkçe; DTO `record`;
  hatalar `ApiException` alt sınıfları; controller'da try/catch yok; model adı koda yazılmaz.
- Veritabanı değişmez: yeni migration yok; `ai_call_logs` işlemi `AiOperation.QUICK_ANALYSIS`.
- Ham CV metni, e-posta/telefon değerleri yanıta konmaz.
- Başvuru sonrası analiz (`AiAnalysisResult`, `analysis()` şeması, İK ekranları) değişmez.
- Rate limit: `cv-check` 10 / saat / kullanıcı.
- `after` önerileri uydurma deneyim/sayı içermez; eksik sayı `[%X]` yer tutucusu.
- ATS puanı = `round(0.6 × anahtar kelime kapsamı + 0.4 × biçim puanı)`; kapsamda zorunlu anahtar kelimeler 2 kat.
- Web tasarımı "canlı azur" (CLAUDE.md); yeni grafik kütüphanesi yok. Mobil satırlar dar ekranda `Wrap`/`Flexible`.
- Komutlar: backend `.\mvnw.cmd`, Docker açıkken DB testleri atlanmamalı; web `npm test`, `npm run lint`, `npm run build`,
  `npx prettier --check .`; mobil `flutter analyze`, `flutter test`, `dart format --set-exit-if-changed lib test`.

## Review Focus

1. İlan kontrol ile başvuru arasında kapanırsa → kontrol 422 "Bu ilan başvuruya kapalı." (Task 4 testi).
2. `jobId` ve `jobText` ikisi birden ya da hiçbiri → 400, Türkçe mesaj (Task 4 controller testi).
3. Modelin `before` alıntısı CV'de geçmiyorsa (uydurma) → `before` boşaltılır, öneri kalır (Task 4 servis testi).
4. Web'de rapor alındıktan sonra PDF değiştirilirse eski rapor kaybolur; "Bu CV ile başvur" yalnızca kontrol edilen
   dosyayla çalışır (Task 6 testi).
5. Uzun Türkçe şart/öneri metinleri 320 px ve %130 yazıda taşmaz (Task 7 dar ekran testi).

---

### Task 1: Yapay zekâ rapor şeması, DTO'lar ve doğrulama

**Files:**
- Create: `backend/src/main/java/com/example/aihire/enums/{RequirementImportance,RequirementStatus,ScoreCategory,ImprovementPriority}.java`
- Create: `backend/src/main/java/com/example/aihire/dto/response/CvCheckAiResult.java`
- Modify: `backend/src/main/java/com/example/aihire/service/AiResponseSchemas.java`, `AiResponseValidator.java`
- Test: `backend/src/test/java/com/example/aihire/service/AiResponseValidatorTest.java`

**Interfaces:**
- Produces:
  - `enum RequirementImportance { REQUIRED, PREFERRED }`, `enum RequirementStatus { MET, PARTIAL, MISSING }`,
    `enum ScoreCategory { TECHNICAL_SKILLS, EXPERIENCE, EDUCATION, PROJECTS }`, `enum ImprovementPriority { HIGH, MEDIUM, LOW }`
  - `record CvCheckAiResult(String verdict, String summary, int matchScore, List<ScoreItem> scoreBreakdown,
    List<RequirementCheck> requirements, List<JobKeyword> keywords, List<ContentIssue> contentIssues,
    List<Improvement> improvements, List<String> interviewQuestions)` ve iç içe record'lar:
    `ScoreItem(ScoreCategory category, int score, String comment)`,
    `RequirementCheck(String requirement, RequirementImportance importance, RequirementStatus status, String evidence, String note)`,
    `JobKeyword(String term, RequirementImportance importance)`, `ContentIssue(String issue, String suggestion)`,
    `Improvement(ImprovementPriority priority, String title, String detail, String before, String after)`
  - `AiResponseSchemas.cvCheck(): Map<String,Object>` (enum alanları `STRING` + `enum` listesi; dizi sınırları aşağıda)
  - `AiResponseValidator.validateCvCheck(CvCheckAiResult)` → geçersizse `AiResponseValidationException`

- [ ] **Step 1: Failing testler** (`AiResponseValidatorTest`): `validCvCheck()` yardımcı nesnesi (tam geçerli örnek) ile
  - `gecerliCvKontroluKabulEdilir` → exception yok
  - `cvKontroluPuanKirilimiTamDortVeFarkliKategoriOlmali` → 3 öğe ve tekrar eden kategori → exception
  - `cvKontroluSartSayisi3ile12Arasinda` (2 ve 13 → exception)
  - `cvKontroluAnahtarKelime5ile20VeTekrarsiz` (4; 21; büyük/küçük harf farkıyla tekrar "Java"/"java" → exception)
  - `cvKontroluOneri3ile8Arasinda`, `cvKontroluIcerikSorunuEnFazla6`, `cvKontroluTamUcSoru`
  - `karsilananSartKanitIcermeli` (status MET + boş evidence → exception; MISSING + boş evidence → kabul)
  - `cvKontroluPuanlar0ile100` (matchScore 101, kırılım skoru -1 → exception); null liste → exception
- [ ] **Step 2:** `.\mvnw.cmd -q test -Dtest=AiResponseValidatorTest` → derleme hatası/FAIL.
- [ ] **Step 3:** enum'ları, record'u, `cvCheck()` şemasını (sıra: tasarımdaki alan sırası; `scoreBreakdown` 4–4,
  `requirements` 3–12, `keywords` 5–20, `contentIssues` 0–6, `improvements` 3–8, `interviewQuestions` 3–3) ve
  `validateCvCheck` yaz. Tekrar kontrolü için mevcut `foldCase` kullanılır.
- [ ] **Step 4:** aynı komut → PASS.
- [ ] **Step 5:** commit `CV kontrolü: yapay zekâ rapor şeması ve doğrulama`.

### Task 2: ATS ölçümü (`AtsInspector`)

**Files:**
- Create: `backend/src/main/java/com/example/aihire/service/AtsInspector.java`
- Create: `backend/src/main/java/com/example/aihire/dto/response/CvCheckReport.java`
- Modify (gerekirse): `backend/src/test/java/com/example/aihire/support/TestPdfs.java` (görselli PDF üretici)
- Test: `backend/src/test/java/com/example/aihire/service/AtsInspectorTest.java`

**Interfaces:**
- Consumes: `PdfService.ExtractedPdf(String text, String sha256, int pageCount, byte[] bytes)` (metin ham/maskesiz),
  `CvCheckAiResult.JobKeyword`.
- Produces:
  - `record CvCheckReport(String verdict, String summary, int matchScore, List<CvCheckAiResult.ScoreItem> scoreBreakdown,
    List<CvCheckAiResult.RequirementCheck> requirements, List<CvCheckAiResult.Improvement> improvements,
    List<String> interviewQuestions, Ats ats)`; iç record'lar
    `Ats(int score, int keywordCoverage, List<KeywordMatch> keywords, List<AtsCheck> checks, List<CvCheckAiResult.ContentIssue> contentIssues)`,
    `KeywordMatch(String term, RequirementImportance importance, boolean found)`,
    `AtsCheck(String key, String label, boolean passed, String detail)`
  - `@Component AtsInspector`:
    `List<CvCheckReport.AtsCheck> inspect(PdfService.ExtractedPdf pdf)`,
    `List<CvCheckReport.KeywordMatch> matchKeywords(String cvText, List<CvCheckAiResult.JobKeyword> keywords)`,
    `static int keywordCoverage(List<CvCheckReport.KeywordMatch>)`, `static int atsScore(int coverage, List<CvCheckReport.AtsCheck>)`

Kontroller (key / Türkçe label / geçme ölçütü):
| key | label | ölçüt |
|---|---|---|
| `TEXT_READABLE` | Metin okunabiliyor | her zaman geçer (okunamayan PDF zaten `PdfService`'te 422) |
| `PAGE_COUNT` | Uzunluk | 1–2 sayfa; 3+ kalır, detail "3 sayfa; 1–2 sayfa önerilir" |
| `SECTION_HEADINGS` | Standart bölüm başlıkları | deneyim, eğitim, yetenek başlığının üçü de var; detail eksikleri sayar |
| `CONTACT_INFO` | İletişim bilgisi | e-posta **ve** telefon kalıbı var (değerler detail'e yazılmaz) |
| `IMAGES` | Görsel | sayfalarda görsel yok; varsa "ATS görseldeki metni okuyamaz" |
| `SPECIAL_CHARS` | Özel karakter ve ikon | U+E000–U+F8FF aralığında karakter yok |

Başlık eşleşmesi: en fazla 40 karakterlik satır, `foldCase` sonrası şunlardan biriyle başlar —
deneyim: `deneyim`, `iş deneyimi`, `tecrübe`, `experience`, `work experience`, `employment`;
eğitim: `eğitim`, `öğrenim`, `education`; yetenek: `yetenek`, `beceri`, `yetkinlik`, `teknik beceri`, `skills`, `technical skills`.
Anahtar kelime: `foldCase` + boşlukları teke indirme sonrası `(?<![\p{L}\p{N}])` + `Pattern.quote(term)` + `(?![\p{L}\p{N}])`
(birebir; "Postgres" ≠ "PostgreSQL"). Kapsam = round(100 × Σbulunan ağırlık / Σağırlık), REQUIRED=2, PREFERRED=1.
Biçim puanı = round(100 × geçen / toplam kontrol).

- [ ] **Step 1: Failing testler** (`TestPdfs.pdf(pages, text)` ile):
  - `ikiSayfalikBasliklariVeIletisimiOlanCvTumBicimKontrollerindenGecer`
  - `ucSayfaUzunlukKontrolundenKalir` (detail "3 sayfa" içerir)
  - `eksikBaslikDetaydaAdlandirilir` (yalnızca "Eğitim" var → detail "Deneyim" ve "Yetenek" içerir)
  - `iletisimDegeriDetayaYazilmaz` (detail ne e-postayı ne telefonu içerir)
  - `gorselliPdfGorselKontrolundenKalir` (TestPdfs'e küçük bir görsel ekleyen yardımcı)
  - `ozelKullanimAlaniKarakteriYakalanir` ("" içeren metin)
  - `anahtarKelimeBirebirVeTurkceHarfDuyarsizAranir` ("İLETİŞİM" ↔ "iletişim" bulunur; "Postgres" CV'de "PostgreSQL" iken bulunmaz;
    "Java" "JavaScript" içinde bulunmaz)
  - `kapsamZorunluyuIkiKatSayar` (REQUIRED bulundu + PREFERRED yok → 67)
  - `atsPuaniFormulu` (kapsam 50, 6 kontrolden 3'ü geçti → round(0.6×50 + 0.4×50) = 50)
- [ ] **Step 2:** `.\mvnw.cmd -q test -Dtest=AtsInspectorTest` → FAIL.
- [ ] **Step 3:** `CvCheckReport` ve `AtsInspector` yaz (görseller: `PDDocument` + sayfa kaynaklarında `PDImageXObject` var mı).
- [ ] **Step 4:** aynı komut → PASS.
- [ ] **Step 5:** commit `CV kontrolü: ATS ölçümü`.

### Task 3: Prompt, Gemini çağrısı ve mock yanıt

**Files:**
- Create: `backend/src/main/resources/prompts/cv-check.system.txt`
- Modify: `service/PromptBuilder.java`, `service/GeminiService.java`, `service/MockAiResponder.java`
- Test: `PromptBuilderTest.java`, `GeminiServiceTest.java`, `MockAiResponderTest.java`

**Interfaces:**
- Consumes: Task 1 tipleri.
- Produces: `PromptBuilder.cvCheck(String maskedCv, JobContext job): Prompt`;
  `GeminiService.cvCheck(String maskedCv, JobContext job): CvCheckAiResult` (operation `QUICK_ANALYSIS`, şema
  `AiResponseSchemas.cvCheck()`, doğrulama `validateCvCheck`); `MockAiResponder.cvCheck(String maskedCv, JobContext job): CvCheckAiResult`.

Sistem prompt'u (mevcut `analysis.system.txt`'in güvenlik ve dil kurallarını aynen taşır) ek kuralları:
rolü "adaya CV'sini bu ilana göre iyileştirmesinde yardım eden kariyer danışmanı"; `requirements` ilandaki her somut
şart; `evidence` CV'den birebir kısa alıntı; `keywords` ilanda yazıldığı biçimde, tekrarsız; `before` CV'den birebir
alıntı (yoksa boş); `after` CV'de olmayan deneyim, araç veya sayı eklemez, sayı yoksa `[%X]`; `contentIssues` ATS içerik
sorunları (ölçülebilir sonuç yokluğu, tutarsız tarih, açılmamış kısaltma vb.); `interviewQuestions` CV'deki projelere
dayalı 3 senaryo sorusu; `verdict` tek cümle.

- [ ] **Step 1: Failing testler:**
  - `PromptBuilderTest.cvKontroluPromptuIlanVeCvBloklariniIcerir` (`<job>`/`<cv>` blokları, sistem metninde "[%X]")
  - `GeminiServiceTest.cvKontroluMockModundaDogrulanmisRaporDoner`
  - `GeminiServiceTest.cvKontroluGecersizYanittaBirKezTekrarlar` (mevcut tekrar testinin kalıbıyla)
  - `MockAiResponderTest.cvKontroluRaporuDogrulamadanGecer` (bilinen yetenek içeren CV/ilan → `validateCvCheck` geçer,
    CV'de olan yetenek MET, olmayan MISSING; `before` boş ya da CV'de geçer)
- [ ] **Step 2:** `.\mvnw.cmd -q test -Dtest="PromptBuilderTest,GeminiServiceTest,MockAiResponderTest"` → FAIL.
- [ ] **Step 3:** prompt dosyası, `PromptBuilder.cvCheck`, `GeminiService.cvCheck`, `MockAiResponder.cvCheck`.
- [ ] **Step 4:** aynı komut → PASS.
- [ ] **Step 5:** commit `CV kontrolü: prompt, Gemini çağrısı ve mock`.

### Task 4: Servis, uç, rate limit; eski hızlı analizin kaldırılması

**Files:**
- Modify: `service/ApplicationService.java` (`quickAnalyze` → `cvCheck`), `controller/ApplicationController.java`,
  `config/RateLimitConfig.java`, `scripts/smoke-test.ps1`
- Delete: `dto/request/QuickAnalyzeRequest.java` (başka kullanımı yoksa)
- Test: `ControllerWebMvcTest.java`, `RateLimitFilterTest.java`, `ApplicationServiceIntegrationTest.java`

**Interfaces:**
- Consumes: Task 2 `AtsInspector`, `CvCheckReport`; Task 3 `GeminiService.cvCheck`.
- Produces: `ApplicationService.cvCheck(UserPrincipal principal, Long jobId, String jobText, MultipartFile file): CvCheckReport`;
  uç `POST /api/applications/cv-check` (multipart: `file` zorunlu, `jobId` ya da `jobText`), `hasRole('CANDIDATE')`,
  `jobText` en fazla 10.000 karakter.

Servis akışı: aday değilse mevcut `requireCandidate`; tam olarak biri yoksa `BadRequestException("İlan seçin ya da ilan
metnini yapıştırın (ikisi birden olmaz).")`; `jobId` → yoksa `ResourceNotFoundException.of("İlan", id)`, kapalıysa
`BusinessRuleException("Bu ilan başvuruya kapalı.")` (başvuruyla aynı); PDF → `pdfService.extract`; maske →
`geminiService.cvCheck`; `before`, maskelenmiş CV'de (foldCase + boşluk teke) geçmiyorsa `""` yapılır;
`atsInspector.inspect(pdf)` + `matchKeywords(pdf.text(), ai.keywords())` → `CvCheckReport`. Hiçbir şey kaydedilmez.

- [ ] **Step 1: Failing testler:**
  - Controller: `cvKontroluYalnizcaAday` (RECRUITER → 403, CANDIDATE → 200, servis `jobId`=5 ile çağrıldı);
    `cvKontroluIlanMetni10000KarakteriAsarsa400` (`VALIDATION_FAILED`); eski `quickAnalyze` testi silinir.
  - RateLimit: `quick-analyze` satırı `/api/applications/cv-check` olur; 11. istek 429.
  - Entegrasyon (`ApplicationServiceIntegrationTest`, mock AI): `cvKontroluIlanIdIleRaporDonerVeKayitBirakmaz`
    (rapor alanları dolu, `ats.checks` 6 öğe, başvuru sayısı değişmez); `cvKontroluIlanMetniyleCalisir`;
    `cvKontroluIkiGirdiBirdenVeyaHicbiri400`; `cvKontroluKapaliIlan422` ; `cvKontroluOlmayanIlan404`;
    `cvKontroluCvdeOlmayanAlintiyiBosaltir` (GeminiService'i `@MockitoBean` ile CV'de olmayan `before` döndüren
    rapora ayarla → yanıtta `before` boş, `after` dolu).
- [ ] **Step 2:** `.\mvnw.cmd -q test -Dtest="ControllerWebMvcTest,RateLimitFilterTest,ApplicationServiceIntegrationTest"` → FAIL.
- [ ] **Step 3:** servis, controller, rate limit kuralı (`cv-check`, 10, HOUR, USER), `quickAnalyze`/DTO kaldırma.
  `smoke-test.ps1`: başvurudan önce `Invoke-Upload '/api/applications/cv-check' $candidate @("jobId=$($job.id)")` →
  `Assert-That` ATS puanı 0–100 ve en az 3 şart.
- [ ] **Step 4:** aynı komut → PASS; ardından `.\mvnw.cmd verify` (Docker açık) → BUILD SUCCESS, 0 atlanan, servis kapsamı ≥ %70.
- [ ] **Step 5:** commit `CV kontrolü: uç ve servis; hızlı analiz ucu kaldırıldı`.

### Task 5: Web — tipler, API ve rapor bileşeni

**Files:**
- Modify: `web/src/api/types.ts` (`QuickAnalysis` → `CvCheckReport` ve iç tipler), `web/src/api/candidate.ts`
- Create: `web/src/components/CvCheckReport.tsx`, `web/src/components/cv-check-report.test.tsx`

**Interfaces:**
- Produces:
  - TS tipleri backend record'larıyla aynı adlar/alanlar (`CvCheckReport`, `ScoreItem`, `RequirementCheck`, `Improvement`,
    `ContentIssue`, `KeywordMatch`, `AtsCheck`, `Ats`; enum'lar string union).
  - `checkCv(target: { jobId: number } | { jobText: string }, file: File): Promise<CvCheckReport>` (`/applications/cv-check`,
    `timeout: AI_TIMEOUT_MS`); `quickAnalyze` kaldırılır.
  - `CvCheckReportView({ report, actions }: { report: CvCheckReport; actions?: ReactNode })`

Bölüm başlıkları (birebir): "Genel tablo", "İlanın şartları", "ATS uygunluğu", "Yapılacaklar", "Mülakatta sorulabilecekler".
Etiketler: kategori Teknik yetkinlik / Deneyim / Eğitim / Projeler; durum metinle (renk tek başına değil) Karşılanıyor /
Kısmen / Eksik; önem Zorunlu / Tercih; öncelik Yüksek / Orta / Düşük. Uyum ve ATS puanı `ScoreRing`; bulunan anahtar
kelime `marker`, bulunamayan kesik çizgili hap; ATS altında "Nasıl hesaplandı: anahtar kelime kapsamı %60, biçim
kontrolleri %40." `before` boşsa yalnızca "Öneri:" satırı.

- [ ] **Step 1: Failing test** `cv-check-report.test.tsx`: örnek rapor ile — beş başlık görünür; "Karşılanıyor",
  "Kısmen", "Eksik" metinleri; uyum ve ATS puanı ekran okuyucu etiketleriyle; bulunmayan anahtar kelime "CV'de yok"
  erişilebilir etiketi; kalan biçim kontrolünün detail'i görünür; `before` boş öneride "Önce" yok; `actions` render edilir.
- [ ] **Step 2:** `npx vitest run src/components/cv-check-report.test.tsx` → FAIL.
- [ ] **Step 3:** tipler, `checkCv`, bileşen.
- [ ] **Step 4:** aynı komut → PASS.
- [ ] **Step 5:** commit `Web: CV kontrolü raporu bileşeni`.

### Task 6: Web — ilan sayfası ve "CV kontrolü" sayfası

**Files:**
- Modify: `web/src/pages/candidate/JobDetailPage.tsx`, `web/src/routes.tsx`, `web/src/layout/AppLayout.tsx`,
  `web/src/pages/candidate/RecommendationsPage.tsx`
- Rename: `QuickAnalyzePage.tsx` → `CvCheckPage.tsx` (`export function CvCheckPage`)
- Test: `web/src/pages/candidate/candidate-flow.test.tsx`

**Interfaces:**
- Consumes: Task 5 `checkCv`, `CvCheckReportView`; mevcut `applyToJob(jobId, file)`.
- Produces: rota `/aday/cv-kontrolu` (lazy `CvCheckPage`); `/aday/hizli-analiz` → `<Navigate to="/aday/cv-kontrolu" replace />`;
  menü etiketi "CV kontrolü"; öneriler sayfasındaki bağlantılar "CV kontrolü yap".

İlan sayfası: başvuru formunda PDF seçiliyken ikincil düğme "Önce CV'mi kontrol et" (dosya yokken devre dışı, istekte
"CV kontrol ediliyor…" bekleme metni); rapor formun altında, `actions` = "Bu CV ile başvur" (mevcut başvuru mutasyonunu
aynı dosyayla çalıştırır). Dosya değişince rapor silinir. CV kontrolü sayfası: ilan metni + PDF → rapor (başvur düğmesi yok).

- [ ] **Step 1: Failing testler:**
  - `ilanSayfasindaCvKontroluRaporuGosterirVeAyniDosyaylaBasvurur` (`checkCv` `{jobId}` ve dosyayla çağrıldı; "Bu CV ile
    başvur" → `applyToJob(jobId, aynı File)`)
  - `dosyaDegisinceEskiRaporKaybolur`
  - `cvKontroluSayfasiIlanMetniyleRaporAlir` (eski hızlı analiz testinin yerine; `checkCv({jobText})`)
  - `eskiHizliAnalizAdresiCvKontrolunaYonlenir`
  - kontrol hatasında backend mesajı gösterilir (422 "Bu ilan başvuruya kapalı.")
- [ ] **Step 2:** `npx vitest run src/pages/candidate` → FAIL.
- [ ] **Step 3:** sayfa değişiklikleri.
- [ ] **Step 4:** `npm test -- --run`, `npm run lint`, `npx prettier --check .`, `npm run build` → hepsi temiz.
- [ ] **Step 5:** commit `Web: ilan sayfasında CV kontrolü; hızlı analiz CV kontrolü oldu`.

### Task 7: Mobil — model, API, rapor ekranı

**Files:**
- Modify: `mobile/lib/core/models/candidate_models.dart`, `mobile/lib/core/api/candidate_api.dart`,
  `mobile/lib/features/candidate/job_detail_screen.dart`
- Create: `mobile/lib/features/candidate/cv_check_screen.dart`
- Test: `mobile/test/features/candidate_flow_test.dart`, `mobile/test/features/narrow_screen_test.dart`,
  `mobile/test/support/candidate_fixtures.dart` (`cvCheckJson()`), `mobile/test/core/candidate_models_test.dart`

**Interfaces:**
- Consumes: uç `POST /applications/cv-check` (`jobId`, `file`).
- Produces: `CvCheckReport.fromJson` (+ iç sınıflar, web ile aynı alan adları);
  `Future<CvCheckReport> checkCv(int jobId, PdfFile file)` (gönderim 60 sn, alım 150 sn);
  `CvCheckScreen({required Job job, required PdfFile file})` — raporu yükler; alttaki "Bu CV ile başvur" başvuruyu
  gönderir ve `Navigator.pop<Application>(application)`; ilan ekranı dönen başvuruyla kendini yeniler.

İlan ekranı: "Başvur"un yanında "Önce CV'mi kontrol et" (PDF seçer, `CvCheckScreen`'i açar). Rapor ekranı web'deki
beş bölüm ve etiketlerle; `PageFrame` bandında uyum ve ATS `ScoreRing`'leri.

- [ ] **Step 1: Failing testler:**
  - `candidate_models_test`: `cvKontroluRaporuAyristirilir` (enum'lar, iç listeler)
  - `candidate_flow_test`: `ilan ekranında CV kontrolü raporu gösterilir ve aynı CV ile başvurulur`
    (beş başlık; "Bu CV ile başvur" → `POST /applications/apply` istek gönderildi; ilan ekranında "Başvurunu gör")
  - `narrow_screen_test`: aday döngüsüne CV kontrolü ekranı eklenir (uzun şart ve öneri metinleriyle), 1.0 ve 1.3.
- [ ] **Step 2:** `flutter test` → FAIL.
- [ ] **Step 3:** model, API, ekran, ilan ekranı düğmesi.
- [ ] **Step 4:** `dart format --set-exit-if-changed lib test`, `flutter analyze`, `flutter test` → temiz.
- [ ] **Step 5:** commit `Mobil: ilan ekranında CV kontrolü`.

### Task 8: Belgeler ve uçtan uca doğrulama

**Files:**
- Modify: `README.md` (özellikler, uç listesi, test sayıları), `CLAUDE.md` (hızlı analiz notları → CV kontrolü;
  test sayıları)

- [ ] **Step 1:** belgeleri güncelle (hızlı analiz geçen yerler, yeni uç, rate limit tablosu, test sayıları).
- [ ] **Step 2:** `docker compose up -d --build`, ardından `.\scripts\smoke-test.ps1 -WebUrl http://localhost:5175 -ApiUrl http://localhost:8082`
  (önce `AI_MOCK_ENABLED=true`, sonra gerçek Gemini ile) → "Duman testi geçti".
- [ ] **Step 3:** tarayıcıda demo aday ile ilan sayfasında kontrol → rapor → "Bu CV ile başvur"; mobil Chrome önizlemede aynı akış.
- [ ] **Step 4:** commit `Belgeler: CV kontrolü ve ATS raporu`.
