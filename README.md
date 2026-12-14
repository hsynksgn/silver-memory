# AI-Hire & Interview Assistant

Yapay zekâ destekli işe alım ve teknik mülakat platformu.
Spring Boot 4.1 (Java 21) + PostgreSQL 16/pgvector + Google Gemini · React (web) · Flutter (mobil)

## Durum

| Faz | İçerik | Durum |
| --- | --- | --- |
| 1 | Altyapı, Flyway migration'ları, entity'ler, repository'ler | ✅ Tamamlandı |
| 2 | DTO, validation, hata yönetimi, durum makinesi | ✅ Tamamlandı |
| 3 | Güvenlik (JWT, sahiplik, rate limit) ve sistem yapılandırması | ✅ Tamamlandı |
| 4 | AI motoru, adaptif mülakat, SSE, KVKK, REST API | ✅ Tamamlandı (4a: PDF, PII maskeleme, Gemini, embedding; 4b: async analiz, toplu yükleme, SSE, temel servisler; 4c: adaptif mülakat, KVKK veri hakları; 4d: REST controller'lar, SSE uçları, demo veri) |
| 5 | React web uygulaması | ✅ Tamamlandı (5a ✅: altyapı, giriş/kayıt, oturum, canlı bildirim; 5b ✅: İK paneli (ilanlar, toplu CV yükleme ve canlı ilerleme, karşılaştırma matrisi, yetenek havuzu, başvuru detayı); 5c ✅: aday paneli (sana özel ilanlar, başvuru, başvurularım, 4 haftalık yol haritası, canlı mülakat simülatörü, CV kontrolü + ATS raporu (ilan sayfasından ve `/aday/cv-kontrolu`), ayarlar/verilerim); mavi-beyaz yeniden tasarım ✅ (sayfa bantları, puan halkaları, grafikler); 5d ✅: web Docker imajı + Nginx (/api proxy, SSE, güvenlik header'ları), Swagger üretimde kapalı, proxy arkasında gerçek istemci IP'si, uçtan uca duman testi) |
| 6 | Flutter mobil uygulaması | ✅ Tamamlandı (6a ✅: proje, mavi-beyaz tema, dio + JWT, güvenli oturum deposu, giriş/kayıt + rıza, SSE istemcisi; 6b ✅: aday ekranları — öneriler, ilan arama, PDF ile başvuru, başvurularım, analiz ve 4 haftalık yol haritası kartları, geri çekme, mülakat ve rapor paylaşımı, profil CV'si, ilan ekranından "Önce CV'mi kontrol et" ile CV kontrolü raporu; 6c ✅: İK ekranları — ilanlar, istatistikler ve puan dağılımı, puana göre adaylar, mülakata çağırma/reddetme, paylaşılan mülakat raporları, ilanı kapatma; sonradan eklenen: yeni ilan, ilan düzenleme, aday CV'sini indirme) |

## Klasör yapısı

```text
ai-hire/
├── docker-compose.yml        # db + api + web (Nginx)
├── .env.example              # ortam değişkenleri şablonu
└── backend/
    ├── pom.xml
    ├── mvnw / mvnw.cmd       # Maven wrapper: Maven kurmadan derleme
    ├── Dockerfile
    └── src/
        ├── main/java/com/example/aihire/
        │   ├── config/       # Security (CORS, JWT), Async, Cache, OpenAPI, RestClient, Resilience, RateLimit, ayar kayıtları
        │   ├── dto/          # request (validation kurallı) ve response DTO'ları
        │   ├── entity/       # 7 tablo için JPA entity'leri (+ jsonb değer tipleri)
        │   ├── enums/        # Rol, durum, zorluk vb.
        │   ├── exception/    # ErrorCode, iş hataları, GlobalExceptionHandler
        │   ├── mapper/       # entity <-> DTO dönüşümleri
        │   ├── repository/   # Spring Data repository'leri + pgvector sorguları
        │   ├── security/     # JwtService, JWT filtresi, SSE ticket, rate limit filtresi, OwnershipGuard
        │   ├── statemachine/ # başvuru durum geçiş kuralları
        │   └── util/         # VectorUtils
        ├── main/resources/
        │   ├── application.properties
        │   ├── application-dev.properties
        │   └── db/migration/ # V1 eklenti, V2 tablolar, V3 indeksler
        └── test/java/...     # repository ve birim testleri
├── mobile/                   # Flutter (Android) mobil uygulama
├── scripts/smoke-test.ps1    # Docker ortamı için uçtan uca duman testi
└── web/                      # React 19 + TypeScript + Vite; Dockerfile + nginx/default.conf
    ├── vite.config.ts        # /api -> backend proxy (geliştirme), Vitest ayarı
    └── src/
        ├── api/              # Axios istemcisi (JWT), DTO tipleri, hata ayrıştırma, sorgu anahtarları
        ├── auth/             # oturum (otomatik çıkış), rota koruması, form kuralları
        ├── sse/              # useSse: bilet + fetch-event-source + yeniden bağlanma, sorgu yenileme
        ├── components/       # ortak form/uyarı bileşenleri
        ├── layout/           # oturum açık düzen (menü, canlı bağlantı göstergesi)
        └── pages/            # giriş, kayıt, rol ana sayfaları
```

## Gereksinimler

- **Java 21** (JDK). Kontrol: `java -version`
- **Docker Desktop** (veritabanı ve testler için)
- Maven kurmana gerek yok; proje içindeki `mvnw` kendisi indirir.

### İlk kurulumda bir kez yapılacak

`mvnw`'nin çalışması için `backend/maven-wrapper.properties` dosyasının `backend/.mvn/wrapper/` klasörüne taşınması gerekir
(dosya uzaktan oraya yazılamadığı için ayrı gönderildi):

```powershell
# Windows PowerShell, backend klasörünün içindeyken
New-Item -ItemType Directory -Force .mvn\wrapper | Out-Null
Move-Item maven-wrapper.properties .mvn\wrapper\
```

```bash
# Linux / macOS
mkdir -p .mvn/wrapper && mv maven-wrapper.properties .mvn/wrapper/
```

## Çalıştırma

### Seçenek A: Her şey Docker'da

```bash
# 1. Ortam dosyasını oluştur
cp .env.example .env          # Windows PowerShell: Copy-Item .env.example .env
# 2. .env içinde DB_PASSWORD ve JWT_SECRET'i doldur; Gemini anahtarı yoksa AI_MOCK_ENABLED=true yap
# 3. Başlat
docker compose up --build
```

- **Uygulama:** <http://localhost:5173> (web container'ındaki Nginx). Tarayıcı yalnızca buraya bağlanır; Nginx
  `/api` isteklerini Docker ağı üzerinden API'ye iletir, bu yüzden CORS gerekmez.
- **API sağlık kontrolü:** <http://localhost:8080/actuator/health> → `{"status":"UP"}`. API portu yalnızca bu
  bilgisayara (`127.0.0.1`) açılır; başka bilgisayarlar API'ye Nginx'i atlayarak bağlanamaz.
- Servisler sırayla açılır: veritabanı sağlıklı → API sağlıklı → web. `docker compose ps` ile durum görülür.
- Bu bilgisayarda 5432 ve 8080 doluysa `.env`'de `DB_PORT=55432` ve `API_PORT=8081` ver (web için `WEB_PORT`).
- Üretim profilinde demo hesap yoktur; ilk kullanıcılar arayüzden kayıt olur.

**Uçtan uca duman testi** (yığın ayaktayken; her çalıştırmada rastgele yeni kullanıcılar açar):

```powershell
.\scripts\smoke-test.ps1 -WebUrl http://localhost:5173 -ApiUrl http://localhost:8080
```

Nginx (SPA yönlendirmesi, güvenlik header'ları), Swagger'ın kapalı olması, kayıt/giriş, ilan, PDF ile başvuru,
SSE ile canlı analiz bildirimi ve 5 turluk mülakat sırayla denetlenir. `AI_MOCK_ENABLED=true` ile çalıştır.

### Seçenek B: Veritabanı Docker'da, backend IDE'de (günlük geliştirme için önerilen)

```bash
cp .env.example .env
docker compose up -d db
cd backend
# Linux / macOS
SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run
# Windows PowerShell
$env:SPRING_PROFILES_ACTIVE="dev"; .\mvnw.cmd spring-boot:run
```

`dev` profili yerel veritabanı için varsayılan kullanıcı adı/şifre (`postgres`/`postgres`) kullanır ve AI mock modunu açar.
`JWT_SECRET` için varsayılan değer **yoktur** (sırlar dosyaya yazılmaz); verilmezse uygulama açılışta açık bir hata ile durur:

```powershell
$env:JWT_SECRET = [Convert]::ToBase64String((1..48 | ForEach-Object { Get-Random -Maximum 256 }))
```
`.env` dosyasında `DB_PASSWORD` değerini değiştirdiysen aynı değeri ortam değişkeni olarak da vermelisin.

IntelliJ'de: `AiHireApplication` → Run Configuration → *Active profiles* alanına `dev` yaz.

**Port çakışması:** Bilgisayarda kurulu bir PostgreSQL 5432'yi kullanıyorsa `docker compose up -d db` hata vermeden
açılır ama `localhost:5432` bağlantıları kurulu PostgreSQL'e gider; backend "password authentication failed" ile durur.
Benzer şekilde PostgreSQL ile gelen PEM aracı 8080'i kullanabilir. Hangi programın portu tuttuğunu görmek için:

```powershell
Get-NetTCPConnection -LocalPort 5432,8080 -State Listen | ForEach-Object { Get-Process -Id $_.OwningProcess }
```

Bu durumda `.env` içinde `DB_PORT=55432` ver ve backend'i farklı portlarla başlat:

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:55432/ai_hire_db"
$env:SERVER_PORT = "8081"
.\mvnw.cmd spring-boot:run
```

Web uygulamasını da bu porta yönlendir: `$env:VITE_API_PROXY_TARGET = "http://localhost:8081"; npm run dev`.

**Demo veri (isteğe bağlı):** `dev` profilinde `DEMO_PASSWORD` verilirse açılışta `demo-ik@aihire.local` (İK),
`demo-aday@aihire.local` (aday) hesapları ve 3 örnek ilan eklenir; ikisinin şifresi de `DEMO_PASSWORD`'dür
(en az 8 karakter, harf ve rakam). Değişken boşsa demo veri eklenmez; hesaplar zaten varsa tekrar eklenmez.

```powershell
$env:DEMO_PASSWORD = "Demo1234"
```

API dokümantasyonu (yalnızca `dev` profilinde ya da `SWAGGER_ENABLED=true` ile açık): `http://localhost:8080/swagger-ui.html`

### Web uygulaması (geliştirme)

Node.js 20.19+ gerekir (geliştirmede 24 kullanıldı). Backend 8080'de çalışırken:

```powershell
cd web
npm install
npm run dev
```

`http://localhost:5173` açılır. Vite, `/api` isteklerini `http://localhost:8080`'e yönlendirir; tarayıcı tek
adrese konuştuğu için CORS ayarı gerekmez. Backend başka bir adresteyse `VITE_API_PROXY_TARGET` ile verilir.

### Mobil uygulama (Flutter)

Flutter 3.41+ gerekir. Backend adresi derlemede `API_BASE_URL` ile verilir (sonuna `/api` uygulama ekler):

```powershell
cd mobile
flutter pub get
# Android emülatöründe: 10.0.2.2 emülatörden bilgisayara ulaşan özel adrestir
flutter run --dart-define=API_BASE_URL=http://10.0.2.2:8080
# Emülatör yoksa tarayıcıda telefon boyutunda önizleme (backend'in CORS listesine bu adres eklenmeli:
# CORS_ALLOWED_ORIGINS=http://localhost:5180)
flutter run -d web-server --web-port 5180 --dart-define=API_BASE_URL=http://localhost:8080
```

- JWT, `flutter_secure_storage` ile şifreli saklanır; sunucu 401 dönerse veya token süresi dolarsa oturum kapanır.
- Canlı bildirimler: Android'de dio akışı (`ResponseType.stream`); tarayıcı önizlemesinde `fetch` akışı
  (dio'nun web adaptörü yanıtı ancak bitince verir). İkisi de aynı ayrıştırıcıyı ve yeniden bağlanma döngüsünü
  kullanır: her denemede yeni bilet, 60 sn sessizlikte yeniden bağlanma, artan bekleme.
- Aday ekranları alt gezinme çubuğuyla açılır: **Öneriler** (profil CV'sine göre), **İlanlar** (arama, PDF ile
  başvuru), **Başvurularım** (analiz, yol haritası, mülakat, geri çekme) ve **Profil** (profil CV'si, yetenek havuzu).
  Yol haritasında tamamlanan haftalar yalnızca cihazda saklanır (backend'de karşılığı yok).
- **CV kontrolü:** ilan ekranında PDF seçilip "Önce CV'mi kontrol et" ile uyum + ATS raporu açılır; rapordan aynı
  dosyayla başvurulabilir. Ayrıntı: aşağıdaki "CV kontrolü ve ATS raporu" bölümü.
- İK ekranları: **İlanların** listesi → ilan ekranı (istatistikler, puan dağılımı, puana göre aday listesi ve durum
  süzgeci, ilanı kapatma/yeniden yayına alma) → aday ekranı (analiz, proje doğrulama soruları, adayın paylaştığı
  mülakat raporları, mülakata çağır/reddet, **CV'yi indir**). **Yeni ilan** (listenin altındaki düğme) ve ilan
  ekranındaki **İlan bilgileri** panelinden **ilanı düzenle**; form web'dekiyle aynı alan ve kurallara sahiptir.
  İndirilen CV Android'de sistemin "Farklı kaydet" penceresiyle (ör. İndirilenler) kaydedilir, Chrome önizlemesinde
  tarayıcı indirir. Toplu CV yükleme, aday karşılaştırma ve yetenek havuzu yalnızca web panelindedir.
- Hata ayıklama derlemesi emülatörden şifresiz HTTP'ye izin verir; sürüm derlemesinde backend HTTPS ile verilmelidir.
- Yazı tipleri (Bricolage Grotesque, Public Sans) `mobile/assets/fonts` içinde uygulamaya gömülüdür; çalışırken
  internetten indirilmez. Lisansları (SIL OFL) uygulamanın lisans ekranında görünür.
- Android uygulama kimliği `com.aihire.mobile`. Sürüm derlemesi (`flutter build apk --release`) için kendi imza
  anahtarını oluştur ve `mobile/android/key.properties` dosyasına yaz (bu dosya ve anahtar git'e eklenmez):

  ```powershell
  keytool -genkey -v -keystore $env:USERPROFILE\ai-hire-upload.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
  ```

  ```properties
  storeFile=C:/Users/<kullanıcı>/ai-hire-upload.jks
  storePassword=<anahtar deposu şifresi>
  keyAlias=upload
  keyPassword=<anahtar şifresi>
  ```

  `key.properties` yoksa sürüm derlemesi hata ayıklama anahtarıyla imzalanır; böyle bir APK dağıtılmamalıdır.
  `flutter doctor` lisans uyarısı verirse `flutter doctor --android-licenses` ile kabul et.

## Testler

Testler gerçek bir PostgreSQL + pgvector veritabanında çalışır (H2 kullanılmaz).

```bash
cd backend
./mvnw test                   # Windows: .\mvnw.cmd test
```

- **Docker açıksa:** Testcontainers otomatik olarak `pgvector/pgvector:pg16` konteyneri başlatır.
- **Docker kapalıysa ve `TEST_DB_URL` verilmediyse:** veritabanı testleri hata vermez, **atlanır** (`Skipped`).
  Çıktıda `Skipped` sayısı 0'dan büyükse Docker Desktop'ı başlatıp (`docker version` çalışmalı) testi tekrarla.
  CI'da atlamak yerine başarısız olsun istersen `REQUIRE_DB_TESTS=true` ver.
- **Docker yoksa alternatif:** Kendi PostgreSQL'ini (pgvector eklentili) gösterebilirsin:

```bash
TEST_DB_URL=jdbc:postgresql://localhost:5432/ai_hire_test \
TEST_DB_USERNAME=postgres TEST_DB_PASSWORD=postgres ./mvnw test
```

Son ölçüm (2026-12-14): **319 backend testi**, hepsi geçiyor (`.\mvnw.cmd verify`, Docker açıkken 0 atlanan).

Test kapsamı (JaCoCo): `.\mvnw.cmd verify` testleri çalıştırır, `backend/target/site/jacoco/index.html` raporunu
üretir ve servis katmanının satır kapsamı %70'in altındaysa başarısız olur (spesifikasyon Bölüm 11). Şu an servis
katmanı %93,7, tüm backend %92,8. (`test` aşaması eşiği denetlemez.)

Web testleri (Vitest + Testing Library; backend gerekmez):

```powershell
cd web
npm test          # testler
npm run lint      # ESLint
npm run build     # TypeScript kontrolü + üretim derlemesi
```

Son ölçüm (2026-12-14): **125 web testi**, hepsi geçiyor.

Mobil testler (birim + widget; ağ ve SSE sahte, backend gerekmez):

```powershell
cd mobile
flutter analyze
flutter test
```

### Sürekli entegrasyon (GitHub Actions)

`.github/workflows/ci.yml` her push ve pull request'te üç işi paralel çalıştırır: backend (`mvnw verify`, kapsam
eşiği dahil; `REQUIRE_DB_TESTS=true` ile veritabanı testleri atlanamaz), web (Prettier, ESLint, Vitest, build) ve
mobil (`dart format`, `flutter analyze`, `flutter test`). AI çağrıları testlerde sahte olduğu için gizli anahtar
gerekmez. Kapsam raporu çalıştırmanın "Artifacts" bölümünden indirilebilir.

Son ölçüm (2026-12-14): **89 mobil test**, hepsi geçiyor. Dar ekran testi (`test/features/narrow_screen_test.dart`) 320 px genişlik ve %130 yazı boyutunda gerçek yazı tipleriyle taşma arar.

## CV kontrolü ve ATS raporu

Aday, başvurmadan önce PDF CV'sini bir ilana göre kontrol ettirir; uyum puanı, şart şart karşılaştırma, ATS
uygunluğu, öncelikli yapılacaklar ve 3 mülakat hazırlık sorusu içeren rapor alır. Rapordan aynı dosyayla başvurulabilir.

- **Uç:** `POST /api/applications/cv-check` (aday rolü; `multipart`: `file` PDF + `jobId` **ya da** `jobText`, ikisi
  birden ya da hiçbiri → 400). Eski `quick-analyze` ucunun yerini alır. Kapalı ilan → 422.
- **Nerede:** web'de ilan sayfasındaki "Önce CV'mi kontrol et" ve "CV kontrolü" sayfası (`/aday/cv-kontrolu`, ilan
  metni yapıştırılarak; eski `/aday/hizli-analiz` adresi buraya yönlendirilir); mobilde ilan ekranı (`CvCheckScreen`).
- **Saklanmaz:** sonuç veritabanına yazılmaz, başvuru sayılmaz, İK'ya görünmez. Ham CV metni, e-posta ve telefon
  yanıta konmaz. Sınır: kullanıcı başına saatte 10 kontrol.
- **ATS puanı** = `round(0.6 × anahtar kelime kapsamı + 0.4 × biçim puanı)`. İlandaki anahtar kelimeleri yapay zekâ
  çıkarır, CV'de geçip geçmediğini sunucu birebir arar (zorunlular 2 kat sayılır); 6 biçim kontrolü (okunabilir
  metin, sayfa sayısı, görseller, standart bölüm başlıkları, iletişim bilgisi, ikon/özel karakter) PDF'ten ölçülür.
- **Sorular:** raporda adaya gösterilen 3 mülakat sorusu hazırlık sorularıdır; İK'nın başvurudaki doğrulama soruları
  adaya yine gösterilmez.

## Güvenlik

- **Kimlik doğrulama:** `POST /api/auth/login` yanıtındaki token sonraki isteklerde `Authorization: Bearer <token>` ile gönderilir.
  Token 24 saat geçerlidir; içinde yalnızca kullanıcı id'si ve rol bulunur (e-posta yok). Rol her istekte veritabanından okunur.
- **Yanıtlar:** token yok / geçersiz → `401 UNAUTHORIZED`, rol yetersiz → `403 ACCESS_DENIED`,
  başkasının kaydı → `404` (kaydın varlığı sızdırılmaz), kota aşımı → `429 RATE_LIMIT_EXCEEDED` + `Retry-After`.
- **Herkese açık uçlar:** kayıt/giriş, `GET /api/jobs`, `GET /api/jobs/{id}`, `GET /api/sse/subscribe` (ticket ile),
  `/actuator/health`, `/actuator/info`, Swagger (açıksa). Geri kalan her şey giriş ister.
- **SSE:** JWT URL'de taşınmaz. İstemci `POST /api/sse/ticket` ile 60 sn geçerli, tek kullanımlık bir ticket alır.
- **Rate limit** (bellek içi, tek instance): giriş/kayıt IP başına 10/dk; cv-check 10/saat, başvuru 20/gün,
  toplu yükleme 10/saat, mülakat başlatma 5/gün, cevap 60/saat, profil CV 10/gün (kullanıcı başına).
- **Açılış doğrulaması:** `JWT_SECRET` 32 bayttan kısaysa veya mock kapalıyken `GEMINI_API_KEY` / `GEMINI_MODEL` boşsa
  uygulama başlamaz ve tüm sorunları tek mesajda listeler.
- **API dokümantasyonu:** <http://localhost:8080/swagger-ui.html> ("Authorize" düğmesine token yapıştırılır).
  Üretimde kapalıdır (`/v3/api-docs` 404); `dev` profilinde veya `SWAGGER_ENABLED=true` ile açılır.
- **Ters proxy ve gerçek IP:** Nginx istemcinin gönderdiği `X-Forwarded-For`'u atar, yerine bağlantının gerçek
  adresini yazar. Backend (`server.forward-headers-strategy=native`) bu header'a yalnızca iç ağdaki proxy'den
  gelirse güvenir. Böylece IP başına rate limit kullanıcının adresine göre çalışır ve sahte header'la atlatılamaz.
- **Nginx güvenlik header'ları:** `Content-Security-Policy` (yalnızca kendi kaynakları), `X-Frame-Options: DENY`,
  `X-Content-Type-Options: nosniff`, `Referrer-Policy`. `index.html` önbelleğe alınmaz, hash'li dosyalar 1 yıl alınır.

## Hata yanıtı biçimi

Tüm hatalar aynı JSON yapısıyla döner. İstemci hatayı `message` metnine göre değil, sabit `code` alanına göre ayırt etmelidir.

```json
{
  "timestamp": "2026-12-08T10:15:30Z",
  "status": 409,
  "error": "CONFLICT",
  "code": "INVALID_STATE_TRANSITION",
  "message": "PROCESSING durumundaki kayıt SHORTLISTED durumuna geçirilemez.",
  "path": "/api/applications/42/status",
  "fieldErrors": []
}
```

Kodların tam listesi: `backend/src/main/java/com/example/aihire/exception/ErrorCode.java`

## Veritabanı şeması

| Tablo | Açıklama |
| --- | --- |
| `users` | Aday ve İK hesapları, profil CV vektörü, KVKK rızaları |
| `job_postings` | İlanlar ve ilan vektörü |
| `batch_uploads` | Toplu CV yükleme işlerinin ilerlemesi |
| `applications` | Başvurular, CV vektörü, AI analiz sonuçları |
| `interview_sessions` | Mülakat simülasyonu oturumları |
| `interview_turns` | Oturumdaki soru-cevap turları |
| `ai_call_logs` | AI çağrılarının maliyet/performans kaydı (içerik saklanmaz) |

Önemli kurallar veritabanında da korunur: aynı adayın aynı ilana ikinci başvurusu (`uk_candidate_job`),
aynı PDF'in aynı ilana ikinci kez yüklenmesi (`uk_job_cv_hash`), bir başvuruda iki aktif mülakat (`uk_active_session`),
İK yüklemelerinin yetenek havuzuna girmesi (`chk_upload_no_pool`) engellenir.
