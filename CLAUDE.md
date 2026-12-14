# AI-Hire & Interview Assistant — Claude Talimatları

## Proje
Staj projesi: yapay zekâ destekli işe alım ve teknik mülakat platformu.
Spring Boot backend + React web + Flutter mobil.

- **Spesifikasyon (tek doğru kaynak):** `../ai_hire_interview_assistant_spesifikasyon_v2.md`
  Bir özellik yazmadan önce ilgili bölümü oku. Spesifikasyonla çelişen bir şey yapman gerekirse önce sor.
- **Durum:** Faz 1 (altyapı, Flyway, entity, repository), Faz 2 (DTO, validation, hata yönetimi,
  mapper, durum makinesi) ve Faz 3 (güvenlik, sistem yapılandırması) tamamlandı. Faz 4a (PDF, PII maskeleme,
  prompt, GeminiService, EmbeddingService) ve Faz 4b (V4 batch_upload_items, async analiz, toplu yükleme, SSE,
  Auth/User/JobPosting/Application servisleri, specification) ve Faz 4c (InterviewService, ConsentService;
  DataRetentionService ve `app.data-retention` ayarı yok — okul projesi kararı) ve Faz 4d (controller'lar, SSE uçları, DataInitializer) tamamlandı;
  backend bitti. 327 backend testi geçiyor (2026-12-14).
  **Faz 5 (React web) tamamlandı:** 5a (altyapı, giriş/kayıt, oturum, useSse), 5b (İK paneli: `/ik` altındaki
  ilan, yükleme, karşılaştırma, havuz, başvuru detayı ekranları) ve 5c (aday paneli: `/aday` altında öneriler,
  ilanlar ve başvuru, başvurularım, kariyer yol haritası, CV kontrolü + ATS raporu (ilan sayfasında ve `/aday/cv-kontrolu`; eski hızlı analiz yerine), ayarlar/verilerim; tam ekran mülakat
  simülatörü `/aday/mulakat/:id`) tamamlandı, 127 web testi geçiyor (2026-12-14). Raporda adaya 3 mülakat hazırlık sorusu gösterilir; İK'nın
  başvurudaki proje doğrulama soruları adaya gösterilmez (kullanıcı kararı).
  5d: `web/Dockerfile` (Node build → root olmayan Nginx, 8080), `web/nginx/default.conf` (/api ve SSE proxy,
  SPA yönlendirmesi, CSP ve güvenlik header'ları; X-Forwarded-For istemciden alınmaz, `$remote_addr` yazılır),
  compose'a `web` servisi (API portu yalnızca 127.0.0.1), Swagger `SWAGGER_ENABLED` ile (prod kapalı, dev açık),
  `server.forward-headers-strategy=native`. Uçtan uca duman testi: `scripts/smoke-test.ps1`.
  **Faz 6 (Flutter mobil) tamamlandı:** 6a (proje, tema, dio + JWT, oturum, giriş/kayıt + rıza, SSE istemcisi)
  ve 6b (aday ekranları: alt gezinmeli `CandidateHome`, öneriler, ilanlar + PDF başvuru, başvurularım, başvuru detayı
  + yol haritası kartları, geri çekme, mülakat + rapor paylaşımı, profil CV'si) ve 6c (İK ekranları: `RecruiterHome` ilan listesi, ilan ekranı: istatistik + puan dağılımı + puana
  göre adaylar + ilanı kapatma, aday ekranı: karar + doğrulama soruları + paylaşılan raporlar) tamamlandı, 89 mobil
  test geçiyor (2026-12-14). Mobilde de ilan ekranında "Önce CV'mi kontrol et" ile CV kontrolü raporu (`CvCheckScreen`)
  var; doğrulama soruları mobilde de adaya gösterilmez (İK ekranında gösterilir). Spesifikasyon
  Bölüm 9'dan farklı olarak (kullanıcı kararı 2026-12-14) mobil İK'da yeni ilan + ilan düzenleme (`JobFormScreen`,
  kurallar `job_validation.dart`, backend `CreateJobRequest` ile aynı) ve aday CV'sini indirme var; toplu yükleme,
  karşılaştırma ve yetenek havuzu mobilde yok (web panelinde).
- Fazlar sırayla yapılır. Bir faz bitmeden sonrakine geçme.

## Ortam
- İşletim sistemi Windows; komutları **PowerShell** için ver.
- Maven kurulu değil, her zaman wrapper kullan: `.\mvnw.cmd` (backend klasöründe).
- Veritabanı testleri Testcontainers ile Docker Desktop'ta koşar. Docker kapalıysa veritabanı testleri hata vermez,
  atlanır (`Skipped`). "Atlandı" sonucunu "geçti" olarak raporlama.
- Docker Desktop bu bilgisayarda zaman zaman kapalı bulunuyor (2026-12-09 ve 2026-12-10'da). Testten önce
  `docker info` ile kontrol et; kapalıysa `$env:LOCALAPPDATA\Programs\DockerDesktop\Docker Desktop.exe` ile başlat
  ve hazır olmasını bekle (30–100 sn). 2026-12-11'de açılmadı: logda (`%LOCALAPPDATA%\Docker\log\host\
  com.docker.backend.exe.log`) "Secrets Engine … engine.sock" hatası; kullanıcı düzeltince açıldı (sebep: bozuk
  `docker-secrets-engine\engine.sock`). "Reset to factory defaults" önerme.
- Bu bilgisayarda 5432'yi kurulu PostgreSQL 18 (`D:\PostgreSQL\18`), 8080'i EDB PEM'in Apache'si kullanıyor; ikisine
  dokunma. Uygulamayı yerelde denerken veritabanını başka portta (ör. 55432) aç, backend'i `SERVER_PORT=8081` ve
  `DB_URL` ile, web'i `VITE_API_PROXY_TARGET=http://localhost:8081` ile başlat.

## Web (Faz 5) kuralları
- Klasör: `web/`. React 19 + TypeScript 6 + Vite 8 + Tailwind 4 (CSS-first `@theme`, `src/index.css`),
  React Router 8 (`react-router` paketi), TanStack Query 5, Axios, `@microsoft/fetch-event-source`, Vitest.
  Spesifikasyonda React 18 yazıyor; React 19 kullanıcı kararıdır. TypeScript 6'da kalındı: typescript-eslint 7'yi desteklemiyor.
- API taban adresi göreli `/api` (geliştirmede Vite proxy, üretimde Nginx). Mutlak backend adresi koda yazılmaz.
- Kullanıcıya dönük metinler Türkçe; backend hata mesajları `api/errors.ts` ile gösterilir.
- Her yeni ekran/hook için Vitest testi; AI ve ağ çağrıları mock'lanır. Komutlar `web` klasöründe:
  `npm test`, `npm run lint`, `npm run build`, `npx prettier --check .`
- Tasarım (kullanıcı kararı 2026-12-12: "canlı azur"; eski koyu lacivert tasarım "çok koyu ve sıkıcı" bulundu):
  açık zemin (`paper` #f2f8ff), yumuşak lacivert metin (`ink`), azur (`brand` #1a73e8) eylem ve veriler, gök mavisi
  (`sky`) geçişler, `ice` açık yüzeyler. Üst çubuk beyaz. Her sayfa `PageHero` bandıyla (parlak azur degrade, ışık
  halkaları, kavisli alt köşe `.hero-curve`) açılır, içerik `PageBody`/`panel` (yumuşak mavi gölge) ile bandın
  üstüne biner; mülakat ekranı `.stage-band`. Puanlar `ScoreRing` (imza öğe; bant üstünde beyaz disk içinde);
  grafikler `components/viz.tsx` (tek ton mavi, ekran okuyucu tablosu, ek kütüphane yok). Sarı fosforlu `marker`
  (metni `marker-ink`) yalnızca "eşleşen" içerik içindir, dekor değildir; eksik yetkinlik kesik çizgili gök mavisi hap.
  Koyu bant tonlarına geri dönme; ama bant beyaz metnin geçtiği her yerde 4.5:1 kontrastı korur (açık ton yalnızca
  sağ üst köşe ışığında). Açık zeminde küçük bağlantı/metin `brand-deep`. Başlık fontu Bricolage Grotesque, metin Public Sans.
- Kök rotada `errorElement: <RouteErrorPage />` var (Türkçe hata ekranı; yeni sürümden sonra indirilemeyen sayfa
  parçasında "Sayfayı yenile" önerir). Yeni rotalar bu kökün `children`'ına eklenir.

## Mobil (Faz 6) kuralları
- Klasör: `mobile/` (paket adı `ai_hire_mobile`). Flutter 3.41 / Dart 3.11, Material 3; spesifikasyondaki paketler:
  `dio`, `flutter_secure_storage`, `file_picker`, `provider`. Yazı tipleri gömülü: `assets/fonts` (Bricolage Grotesque
  + Public Sans; google/fonts değişken TTF'lerinden üretilmiş sabit kalınlıklar 400/600/700/800, pubspec `fonts`,
  `AppFonts`); `google_fonts` paketi kullanılmaz (çalışırken ağdan indirme yok). Yeni kalınlık gerekirse sabit
  dosyası üretilip pubspec'e eklenmeli. Renkler `lib/ui/theme.dart` `AppColors` (web ile aynı "canlı azur" palet; `HeroBand` kavisli azur bant, giriş
  ekranında `curved: false`; kartlar mavi gölgeli; eşleşen yetkinlik sarı `marker`).
- Android uygulama kimliği `com.aihire.mobile`; sürüm imzası `android/key.properties` (git dışı) varsa ondan, yoksa
  hata ayıklama anahtarıyla.
- Backend adresi yalnızca `--dart-define=API_BASE_URL=...` ile verilir; koda mutlak adres yazılmaz.
- Ağ katmanı: ekranlar Dio'yu değil `ApiClient` ve `ApiException`'ı kullanır; durum `provider` ile
  (`SessionController`, `LiveUpdates`). SSE: `SseClient` (dio akışı; Chrome önizlemesinde `fetch`, koşullu import).
- Bu bilgisayarda Android emülatörü yok; görsel kontrol `flutter run -d web-server` ile Chrome'da telefon
  boyutunda yapılır (kullanıcı kararı). `flutter build apk --debug` bu bilgisayarda çalışıyor; `flutter doctor` bazı
  Android SDK lisanslarının kabul edilmediğini söylüyor, kabulü kullanıcıya aittir.
- Ortak parçalar: ekran iskeleti `lib/ui/page_frame.dart` (`PageFrame`: azur bant + üstüne binen içerik; ikisi tek
  sütunda, yoksa örtüşen şeride dokunuş banda gider), veri bileşenleri `lib/ui/data_widgets.dart` (`ScoreRing`,
  `StatusChip`, `SkillChips`, yükleniyor/hata/boş). Uç metotları `ApiClient` uzantıları (`lib/core/api/candidate_api.dart`, `recruiter_api.dart`);
  mülakat raporu parçaları `lib/features/interview/interview_widgets.dart` (aday ve İK ortak);
  PDF seçimi `PdfPicker`, dosya kaydetme `FileSaver` (file_picker `saveFile`: Android'de "Farklı kaydet", web'de
  tarayıcı indirmesi) üzerinden (testte sahte). Bayt indiren isteklerde hata gövdesi `ApiException` içinde
  JSON'a çözülür.
- Dar ekran testi `test/features/narrow_screen_test.dart` (320 px, yazı ölçeği 1.0 ve 1.3, gömülü yazı tipleri
  yüklenerek): yeni ekran eklenince buraya da eklenmeli. Satırlarda sabit `Row` yerine sığmazsa `Wrap`/`Flexible`.
- Widget testinde dönen gösterge (analiz sürüyor) varken `pumpAndSettle` bitmez; o adımlarda kareleri elle ilerlet.
- Her yeni ekran için widget testi: `test/support/fakes.dart` (`TestApp`, `FakeAdapter`); ağ/SSE sahte. Komutlar `mobile` klasöründe: `flutter analyze`, `flutter test`,
  `dart format --set-exit-if-changed lib test` (satır uzunluğu 110).
- Türkçe Windows tuzakları: Dart'ta `toUpperCase/toLowerCase` Türkçe I/İ kuralını uygulamaz; kullanıcı metnini
  büyük/küçük harfe çevirmekten kaçın.

## Teknoloji sürümleri (eski sürüm örneklerine göre kod yazma)
- Java 21, **Spring Boot 4.1.3** (Spring Framework 7, Spring Security 7)
- **Hibernate 7** + `hibernate-vector`, **Jackson 3** (`tools.jackson.*` paketi; `com.fasterxml.jackson.databind` DEĞİL,
  yalnızca anotasyonlar `com.fasterxml.jackson.annotation` altında)
- Flyway 12, PostgreSQL 16 + pgvector, **JUnit 6**, **Testcontainers 2** (`org.testcontainers.postgresql.PostgreSQLContainer`)
- Boot 4 modüler starter adları: `spring-boot-starter-webmvc`, `spring-boot-starter-flyway`,
  test için `spring-boot-starter-*-test`. `@DataJpaTest` paketi: `org.springframework.boot.data.jpa.test.autoconfigure`
- Bağımlılık eklemeden önce sürümün Spring Boot 4 ile uyumlu olduğunu kontrol et.

## Kod kuralları
- **Tüm kodda Türkçe yorum satırları zorunlu:** her sınıfa ve public metoda Javadoc, mantığı açık olmayan satırlara satır içi yorum.
  Yorumlar "ne"yi değil "neden"i açıklasın.
- Kullanıcıya dönük tüm mesajlar (validation, hata) Türkçe.
- Paket yapısı: `com.example.aihire.{config, controller, dto.request, dto.response, entity, enums, exception,
  mapper, repository, security, service, specification, statemachine, util}`
- **Entity:** `@Data` YASAK, yalnızca `@Getter/@Setter`. `equals/hashCode` sadece id üzerinden (mevcut entity'lerdeki kalıp).
  Tüm `@ManyToOne` LAZY; ilişki gereken sorgularda `JOIN FETCH` veya `@EntityGraph`. `open-in-view=false`.
- **Docker Compose:** veritabanı ve API portları yalnızca `127.0.0.1`'e açılır; dışarıya yalnızca `web` (Nginx).
- **Web rotaları:** sayfalar `routes.tsx` içinde `lazy: page(...)` ile ilk ziyarette yüklenir; yeni sayfa da
  böyle eklenir. Testlerde sayfa içeriği `findBy...` ile beklenmeli (ilk karede yoktur).
- **Veritabanı:** Şemayı Flyway yönetir, `ddl-auto=validate`.
  Mevcut migration dosyalarını (V1–V3) **asla değiştirme**; her değişiklik yeni dosya: `V4__aciklama.sql`.
- **DTO:** Java `record`. Request'lerde Bean Validation + Türkçe `message`. Entity asla doğrudan API'den dönmez.
  Şifre hash'i, CV metni ve vektörler hiçbir yanıta konmaz.
- **Hatalar:** `ApiException` alt sınıflarını fırlat (`ResourceNotFoundException`, `BusinessRuleException` ...).
  Yeni hata türü gerekiyorsa `ErrorCode`'a ekle. Controller'da try/catch yazma; `GlobalExceptionHandler` yakalar.
- **Sahiplik ihlali** (başkasının kaydına erişim) → 403 değil **404** (`ResourceNotFoundException`). Kurallar: spesifikasyon Bölüm 7.
- **Başvuru durum değişiklikleri** yalnızca `ApplicationStatusTransitions.validate(...)` kontrolünden sonra yapılır.
- **Gizli değerler** (şifre, JWT secret, API anahtarı) koda veya properties'e yazılmaz; `${ORTAM_DEGISKENI}` kullanılır.
- **Gemini model adları** koda gömülmez; `gemini.model` / `gemini.embedding.model` property'lerinden okunur.
- **AI zaman aşımı zinciri:** kullanıcının beklediği AI çağrıları (CV kontrolü, mülakat, profil CV'si, yetenek havuzu)
  `AiDeadline.forUserRequest(...)` ile `gemini.sync-deadline` (120 sn) içinde kalır: ilk deneme hep yapılır, sonrakiler
  yalnızca connect + read timeout kalan süreye sığıyorsa. Arka plan işleri `AiDeadline.none()`. Sıra korunmalı:
  120 sn < web `AI_TIMEOUT_MS` / mobil 150 sn < Nginx 180 sn; yeni senkron AI ucunun istemcisi de bu zaman aşımını kullanır.
- Native vektör sorgularında vektör `VectorUtils.toPgVector(...)` ile metne çevrilip SQL'de `CAST(:p AS vector)` yapılır.

## Test kuralları
- Her yeni servis, güvenlik bileşeni ve controller için test yaz.
- Veritabanı testleri `AbstractRepositoryTest`'ten türer (gerçek PostgreSQL; H2 kullanma).
- Controller/güvenlik testleri `@WebMvcTest` + `spring-security-test` ile; AI çağrıları mock'lanır, gerçek Gemini çağrılmaz.
- Çalıştırma: `.\mvnw.cmd test`. Kapsam: `.\mvnw.cmd verify` (JaCoCo; servis katmanı satır kapsamı < %70 ise
  başarısız). CI: `.github/workflows/ci.yml` (backend `verify` + `REQUIRE_DB_TESTS=true`, web, mobil).
- **Testler geçmeden bir işi "bitti" sayma.** Derleme veya test hatası varsa düzelt, sonra raporla.

## Çalışma şekli
1. Faza başlamadan önce spesifikasyonun ilgili bölümünü oku ve yapacaklarını kısa bir liste olarak göster.
2. Kodu küçük adımlarla yaz; her adımdan sonra derle (`.\mvnw.cmd -q compile`).
3. Faz sonunda tüm testleri çalıştır, sonucu (kaç test, kaç atlandı) dürüstçe raporla.
4. `README.md`'deki durum tablosunu ve test sayısını güncelle.
5. Bir şeyden emin değilsen (spesifikasyonda yoksa, iki yol da mümkünse) tahmin etme, sor.

## Faz 3 kapsamı (tamamlandı)
`security` paketi: `JwtService`, `JwtAuthenticationFilter`, `CustomUserDetailsService`, `UserPrincipal`,
`SseTicketService`, `RateLimitFilter` (Bucket4j), `OwnershipGuard`.
`config` paketi: `SecurityConfig` (+ CORS, stateless, 401/403 için standart `ErrorResponse`), `AsyncConfig`,
`CacheConfig` (Caffeine), `OpenApiConfig`, `RestClientConfig` (timeout), `ResilienceConfig`,
`AppProperties` (`@ConfigurationProperties` + açılışta doğrulama: JWT_SECRET en az 32 bayt).
Ayrıntılar: spesifikasyon Bölüm 6.7, 6.10, 7 ve 10.
