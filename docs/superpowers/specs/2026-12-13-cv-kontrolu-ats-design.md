# Aday için CV kontrolü ve ATS raporu — tasarım

Tarih: 2026-12-13 · Durum: kullanıcı onayı bekliyor

## Amaç ve neden

Uygulama bugün İK için işe yarıyor, aday için zayıf. Aday analizi ancak **başvurduktan sonra** görüyor; o noktada
CV'sini düzeltmek için geç. "Hızlı analiz" sayfası var ama ilan metninin elle yapıştırılmasını istiyor, ilan
sayfasından ulaşılmıyor ve sonuç kısa (puan, birkaç cümle, etiket listeleri). ATS (işe alım yazılımı) uygunluğuna
hiç bakılmıyor.

Kullanıcının isteği (2026-12-13): aday başvurmadan önce CV'sini ilana göre taratsın, ilana uygunluğunu ve CV'nin
ATS'ye uygunluğunu görsün; sonuç "gerçekten işe yarar", profesyonel bir rapor olsun.

Başarı: aday raporu okuyunca **CV'sinde neyi, nasıl değiştireceğini** bilir; düzeltip tekrar kontrol eder, sonra
aynı CV ile başvurur.

## Kapsam

**Var:**
- İlan sayfasında (web ve mobil) "Önce CV'mi kontrol et": seçilen PDF CV ilana göre kontrol edilir.
- Webdeki "Hızlı analiz" sayfası aynı rapora geçer (ilan metni yapıştırılarak; kayıtlı ilan gerekmez).
- Rapor: genel tablo, şart şart karşılaştırma, ATS uygunluğu, öncelikli yapılacaklar, mülakatta sorulabilecek sorular.
- Rapordan sonra "Bu CV ile başvur" (aynı dosyayla mevcut başvuru akışı).

**Yok (kullanıcı kararı):** başvuru sonrası analiz ve İK ekranları **değişmez** (önerilen 4. madde ertelendi).
Yeni veritabanı tablosu/sütunu yok.

**Yok (benim kararım, düzeltilebilir):**
- Profil CV'siyle kontrol: başvuru ucu dosya istediği için "bu CV ile başvur" akışı bozulurdu; aday PDF'i seçer.
- Kariyer yol haritası CV kontrolü raporunda yok: başvuru sonrası sayfada zaten var; raporun odağı "CV'yi düzelt".
- Hızlı analizin mobil karşılığı (ilan metni yapıştırma) yok; mobilde giriş noktası ilan ekranı.

**Kaçınılacaklar (anti-hedefler):**
- Rapor adaya **olmayan deneyim uydurtmamalı**: yeniden yazım önerileri CV'de olanı daha iyi anlatır; sayı yoksa
  `[%X]` gibi yer tutucu kullanır.
- Kontrol sonucu İK'ya sızmamalı, başvuru sayılmamalı, saklanmamalı.
- ATS puanı yapay zekânın "tahmini" olmamalı: ölçülebilen kısım sunucuda ölçülür (aşağıda).

## Yaklaşımlar

1. **Hepsini yapay zekâya sormak** (format dahil): tek çağrı, basit. Ama model PDF'in yapısını görmez (yalnızca
   maskelenmiş metni görür), ATS puanı tutarsız ve doğrulanamaz olur.
2. **Karma (seçilen):** PDF'ten ölçülebilenleri sunucu ölçer (metin okunabilirliği, sayfa sayısı, görseller,
   standart bölüm başlıkları, iletişim bilgisi varlığı, ikon/özel karakter); anahtar kelime **listesini** yapay zekâ
   ilandan çıkarır, CV'de geçip geçmediğini sunucu **birebir** arar (ATS'ler de birebir eşleştirir). İçerik
   yorumu, şart karşılaştırması ve öneriler yapay zekâdan gelir. Tutarlı, açıklanabilir, testi kolay.
3. **Ayrı ATS kütüphanesi/servisi:** gerçekçi ama ek bağımlılık ve dış servis; okul projesi için ağır.

Seçim: 2, çünkü ATS puanı tekrarlanabilir ve gerekçesi gösterilebilir olur, ek bağımlılık gerektirmez.

## Kullanıcının göreceği

Web ilan sayfası, "Başvur" bölümü:
```
[ CV seç (PDF) ]  cv.pdf
[ Önce CV'mi kontrol et ]   [ Başvur ]
```
Kontrol 5–15 sn sürer (bekleme göstergesi). Rapor aynı sayfada açılır:
```
┌ Uyum 78/100 ─────────┐ ┌ ATS 64/100 ──────────┐
│ "Güçlü aday; 2 kritik eksik kapanırsa çok güçlü" │
└──────────────────────┘ └──────────────────────┘
Puan kırılımı: Teknik 85 · Deneyim 70 · Eğitim 80 · Projeler 75 (her biri bir cümle yorumla)

İlanın şartları
 ✔ Java (zorunlu)        "3 yıl Java ile sipariş servisi…"
 ~ Docker (zorunlu)      yalnızca adı geçiyor, kullanım örneği yok
 ✘ Kubernetes (tercih)   CV'de yok

ATS uygunluğu
 ✔ Metin okunabiliyor   ✔ İletişim bilgisi   ✘ "Deneyim" başlığı bulunamadı   ! 3 sayfa (1–2 önerilir)
 Anahtar kelimeler: 9/14 (%64)  ✔ Java ✔ Spring Boot ✘ CI/CD ✘ REST API …
 İçerik: ölçülebilir sonuç yok; tarih biçimleri tutarsız …

Yapılacaklar (öncelik sırasıyla)
 1. YÜKSEK  Docker deneyimini somutlaştır
    Önce: "Docker biliyorum"
    Sonra: "Sipariş servisini Docker ile paketleyip imaj boyutunu [%X] küçülttüm"
 2. ORTA    "REST API" ifadesini birebir kullan …

Mülakatta sorulabilecekler (3 soru)
[ Bu CV ile başvur ]   [ CV'yi değiştirip tekrar kontrol et ]
```
Webdeki "Hızlı analiz" sayfası aynı raporu ilan metni + PDF ile üretir (başvur düğmesi yok; sayfa adı "CV kontrolü").
Mobil: ilan ekranında PDF seçilince "Önce kontrol et" düğmesi; rapor ayrı ekranda, aynı bölümler, altta "Bu CV ile başvur".

## Teknik tasarım (kararlaştırılanlar)

### Uç
`POST /api/applications/cv-check` (multipart, yalnızca `CANDIDATE`):
- `file` (PDF, zorunlu; mevcut PdfService kuralları: 5 MB, 10 sayfa, en az 200 karakter metin)
- `jobId` **veya** `jobText` (tam olarak biri; ikisi/hiçbiri → 400 doğrulama hatası). `jobId` yoksa 404; ilan kapalıysa
  422 "Bu ilan başvuruya kapalı." (başvuru ucuyla aynı davranış).
- Yanıt: `CvCheckReport` (aşağıda). **Hiçbir şey kaydedilmez** (yalnızca `ai_call_logs`).
- Eski `POST /api/applications/quick-analyze` kaldırılır; web bu uca geçer. Rate limit kuralı yeniden adlandırılır:
  `cv-check` 10/saat/kullanıcı.
- `ai_call_logs` işlemi olarak mevcut `QUICK_ANALYSIS` kullanılır → **migration gerekmez** (CHECK kısıtı değişmez).

### Yapay zekâ çıktısı (`responseSchema`, `AiResponseValidator` ile doğrulanır)
```
verdict            string   (tek cümle başlık)
summary            string   (2–4 cümle)
matchScore         int 0–100
scoreBreakdown     tam 4: {category: TECHNICAL_SKILLS|EXPERIENCE|EDUCATION|PROJECTS, score 0–100, comment}
requirements       3–12:  {requirement, importance: REQUIRED|PREFERRED, status: MET|PARTIAL|MISSING,
                           evidence (CV'den kısa alıntı; MISSING ise boş), note}
keywords           5–20:  {term, importance: REQUIRED|PREFERRED}     (ilandan; CV'de arama sunucuda)
contentIssues      0–6:   {issue, suggestion}                        (ATS içerik sorunları)
improvements       3–8:   {priority: HIGH|MEDIUM|LOW, title, detail, before (CV'den alıntı, boş olabilir), after}
interviewQuestions tam 3: string
```
Geçersiz çıktıda mevcut kural: bir kez tekrar, yine geçersizse 502 benzeri mevcut AI hata yanıtı.
Prompt kuralları (mevcut güvenlik kurallarına ek): CV ve ilan metni veri bloğu içinde (prompt injection önlemi aynen);
`before` CV'den birebir alıntı; `after` uydurma deneyim/sayı içermez, eksik sayılar `[%X]` yer tutucusu;
anahtar kelimeler ilanda geçtiği biçimde yazılır. Dil Türkçe.

### Sunucunun ölçtüğü ATS kısmı (`AtsInspector`, saf Java, PDFBox)
Ham (maskelenmemiş) PDF metni ve belgeden; değerler yanıta **konmaz**, yalnızca geçti/kaldı ve açıklama:
| Kontrol | Geçme ölçütü |
|---|---|
| Metin okunabilir | çıkarılan metin ≥ 200 karakter (taranmış görsel PDF değil) |
| Uzunluk | 1–2 sayfa ✔, 3+ uyarı |
| Standart başlıklar | Deneyim, Eğitim, Yetenek/Beceri başlıkları (TR/EN eş anlamlılar) |
| İletişim bilgisi | e-posta ve telefon kalıbı metinde var |
| Görseller | görsel yoksa ✔; varsa "ATS görseldeki metni okuyamaz" uyarısı |
| Özel karakter/ikon | Unicode özel kullanım alanı karakterleri yoksa ✔ |

Anahtar kelime eşleşmesi: büyük/küçük harf ve Türkçe karakter normalize edilerek, kelime sınırıyla birebir arama
(ATS davranışı; "Postgres" ≠ "PostgreSQL"). Kapsam = bulunan / toplam, zorunlular 2 kat ağırlıklı.

**ATS puanı** = `round(0.6 × anahtar kelime kapsamı + 0.4 × biçim puanı)`; biçim puanı = geçen kontrollerin oranı
. Formül raporda "nasıl hesaplandı" bilgisi olarak gösterilir.

### Yanıt (`CvCheckReport`)
Yapay zekâ alanları + `ats: {score, keywordCoverage, keywords: [{term, importance, found}], checks: [{key, label,
passed, detail}], contentIssues}`. Ham CV metni, e-posta/telefon değerleri yanıta konmaz.

### İstemciler
- Web: ortak `CvCheckReport` bileşeni (mevcut `panel`, `ScoreRing`, `marker` ve durum renkleri; yeni grafik kütüphanesi
  yok). İlan sayfasına "Önce CV'mi kontrol et"; "Hızlı analiz" sayfası "CV kontrolü"ne dönüşür (menü adı da).
  "Bu CV ile başvur" seçili dosyayla mevcut başvuru isteğini atar.
- Mobil: `CvCheckScreen` (ilan ekranından açılır), `candidate_api.dart`'a uç, aynı bölümler; dar ekran testine eklenir.
- Zaman aşımı: istemcilerin yapay zekâ isteği sınırı (150 sn) bu uç için de geçerli.

## Kısıtlar
- CLAUDE.md kuralları: Türkçe yorum/metin, DTO record, hata sınıfları, sahiplik ihlali 404, gizli değer yok,
  model adı yapılandırmadan, V1–V4 değişmez.
- Gerçek Gemini testleri çağrılmaz; `MockAiResponder` yeni şema için örnek rapor üretir (duman testi mock'la geçmeli).
- Testler: servis (doğrulama, ATS ölçümü, puan formülü, anahtar kelime eşleşmesi), controller (yetki, 400/404),
  web bileşen + akış testleri, mobil widget + dar ekran testi. Servis kapsamı ≥ %70 kalır.

## Spesifikasyondan ayrılan noktalar (onayla birlikte kabul edilir)
- Bölüm 8'deki `POST /api/applications/quick-analyze` yerine `POST /api/applications/cv-check`; yanıt `AiAnalysisResult`
  değil `CvCheckReport` (Bölüm 6.2 şeması başvuru analizi için aynen kalır). README ve CLAUDE.md buna göre güncellenir.
- Adaya gösterilen 3 mülakat sorusu: hızlı analizde zaten gösteriliyordu; artık ilan sayfasındaki CV kontrolünde de
  gösterilir. Bunlar her kontrolde yeniden üretilen hazırlık sorularıdır; İK'nın başvurudaki doğrulama soruları adaya
  yine gösterilmez.

## Yapana bırakılanlar
- Başlık eş anlamlı listesinin tam içeriği, normalize ayrıntıları.
- Rapor bölümlerinin görsel ayrıntıları (mevcut "canlı azur" dili içinde).
- Prompt metninin kelimesi kelimesine hali.
