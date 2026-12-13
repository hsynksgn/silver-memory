package com.example.aihire.service;

import com.example.aihire.dto.response.CvCheckAiResult;
import com.example.aihire.dto.response.CvCheckReport;
import com.example.aihire.enums.RequirementImportance;
import com.example.aihire.exception.PdfProcessingException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ATS'nin (başvuru takip sistemi) ölçülebilen kısmını sunucuda hesaplar: biçim kontrolleri, anahtar kelimelerin
 * CV'de birebir aranması ve ATS puanı. Modelin yorumuna bırakılmaz; böylece sonuç tekrarlanabilir olur.
 */
@Component
public class AtsInspector {

    private static final List<String> EXPERIENCE = List.of(
            "deneyim", "iş deneyimi", "tecrübe", "experience", "work experience", "employment");
    private static final List<String> EDUCATION = List.of("eğitim", "öğrenim", "education");
    private static final List<String> SKILLS = List.of(
            "yetenek", "beceri", "yetkinlik", "teknik beceri", "skills", "technical skills");

    private static final int MAX_HEADING_LENGTH = 40;
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+");
    // Türkiye cep/sabit numarası: isteğe bağlı +90/0090 ve 0, alan/operatör kodu [2-5]xx (parantezli olabilir), 3-2-2 gruplama. Ayraçlar yalnızca boşluk, tire, nokta
    // (satır sonu değil) ve numara rakamla başlayıp bitmeli; böylece "09.2018 - 06.2022" ya da TC kimlik no eşleşmez.
    private static final Pattern PHONE_TR = Pattern.compile(
            "(?<![\\d+])(?:(?:\\+|00)90[ \\-]?)?(?:0[ ]?)?\\(?[2-5]\\d{2}\\)?[ \\-.]?\\d{3}[ \\-.]?\\d{2}[ \\-.]?\\d{2}(?!\\d)");
    // Genel uluslararası biçim: "+" ile başlar, ülke kodu ve en az iki rakam grubu (toplam >= 10 rakam ayrıca denetlenir).
    private static final Pattern PHONE_INTL = Pattern.compile("(?<!\\d)\\+\\d{1,3}(?:[ \\-.]?\\(?\\d{2,}\\)?){2,}");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");

    /**
     * Seçilen PDF için altı biçim kontrolünü çalıştırır.
     *
     * @param pdf metni çıkarılmış PDF
     * @return kontrol sonuçları (sabit sırada)
     * @throws PdfProcessingException PDF görsel kontrolü için yeniden açılamazsa
     */
    public List<CvCheckReport.AtsCheck> inspect(PdfService.ExtractedPdf pdf) {
        String text = pdf.text() == null ? "" : pdf.text();
        List<CvCheckReport.AtsCheck> checks = new ArrayList<>();
        // Okunamayan PDF PdfService'te zaten 422 olur; buraya gelen her PDF'nin metni okunabilir.
        checks.add(new CvCheckReport.AtsCheck("TEXT_READABLE", "Metin okunabiliyor", true,
                "ATS metni sorunsuz okuyabilir."));
        checks.add(pageCount(pdf.pageCount()));
        checks.add(headings(text));
        checks.add(contact(text));
        checks.add(images(pdf));
        checks.add(specialChars(text));
        return checks;
    }

    /**
     * Anahtar kelimeleri CV metninde birebir arar (büyük/küçük harf ve Türkçe karakter duyarsız, kelime sınırlı):
     * "Yazılım Testi" ile "Yazilim Testi" eşleşir, "Java" ise "JavaScript" içinde bulunmaz.
     *
     * @param cvText   CV metni
     * @param keywords ilan anahtar kelimeleri
     * @return her anahtar kelime için bulundu bilgisi
     */
    public List<CvCheckReport.KeywordMatch> matchKeywords(String cvText, List<CvCheckAiResult.JobKeyword> keywords) {
        String folded = normalize(cvText == null ? "" : cvText);
        List<CvCheckReport.KeywordMatch> result = new ArrayList<>();
        for (CvCheckAiResult.JobKeyword k : keywords) {
            String term = normalize(k.term());
            // Kelime sınırı: "Java" "JavaScript" içinde, "Postgres" "PostgreSQL" içinde sayılmaz.
            Pattern p = Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(term) + "(?![\\p{L}\\p{N}])");
            result.add(new CvCheckReport.KeywordMatch(k.term(), k.importance(), p.matcher(folded).find()));
        }
        return result;
    }

    /**
     * Ağırlıklı anahtar kelime kapsamı; zorunlu 2, tercih edilen 1 ağırlıklıdır.
     *
     * @param matches anahtar kelime sonuçları
     * @return 0..100 kapsam (kelime yoksa 0)
     */
    public static int keywordCoverage(List<CvCheckReport.KeywordMatch> matches) {
        int total = 0;
        int found = 0;
        for (CvCheckReport.KeywordMatch m : matches) {
            int weight = m.importance() == RequirementImportance.REQUIRED ? 2 : 1;
            total += weight;
            if (m.found()) {
                found += weight;
            }
        }
        return total == 0 ? 0 : (int) Math.round(100.0 * found / total);
    }

    /**
     * ATS puanı = round(0.6 × kapsam + 0.4 × biçim puanı); biçim puanı geçen kontrol oranıdır.
     *
     * @param coverage anahtar kelime kapsamı (0..100)
     * @param checks   biçim kontrolleri
     * @return 0..100 ATS puanı
     */
    public static int atsScore(int coverage, List<CvCheckReport.AtsCheck> checks) {
        long passed = checks.stream().filter(CvCheckReport.AtsCheck::passed).count();
        double format = checks.isEmpty() ? 0 : 100.0 * passed / checks.size();
        return (int) Math.round(0.6 * coverage + 0.4 * format);
    }

    private static CvCheckReport.AtsCheck pageCount(int pages) {
        boolean ok = pages >= 1 && pages <= 2;
        String detail = ok ? pages + " sayfa; ideal uzunluk." : pages + " sayfa; 1–2 sayfa önerilir.";
        return new CvCheckReport.AtsCheck("PAGE_COUNT", "Uzunluk", ok, detail);
    }

    private static CvCheckReport.AtsCheck headings(String text) {
        boolean exp = false;
        boolean edu = false;
        boolean skills = false;
        for (String line : text.split("\\R")) {
            String t = line.trim();
            if (t.isEmpty() || t.length() > MAX_HEADING_LENGTH) {
                continue;
            }
            String f = normalize(t);
            exp |= containsHeadingWord(f, EXPERIENCE);
            edu |= containsHeadingWord(f, EDUCATION);
            skills |= containsHeadingWord(f, SKILLS);
        }
        List<String> missing = new ArrayList<>();
        if (!exp) {
            missing.add("Deneyim");
        }
        if (!edu) {
            missing.add("Eğitim");
        }
        if (!skills) {
            missing.add("Yetenek");
        }
        String detail = missing.isEmpty() ? "Deneyim, Eğitim ve Yetenek başlıkları bulundu."
                : "Eksik başlık: " + String.join(", ", missing) + ".";
        return new CvCheckReport.AtsCheck("SECTION_HEADINGS", "Standart bölüm başlıkları", missing.isEmpty(), detail);
    }

    /**
     * Kısa satırda eş anlamlılardan biri bir kelimenin başında geçiyor mu? Sol kelime sınırı zorunlu, sağda ek
     * serbesttir: "Mesleki Deneyim", "İş Tecrübesi" (tecrübe+si), "Teknik Yetenekler" başlık sayılır.
     */
    private static boolean containsHeadingWord(String folded, List<String> synonyms) {
        for (String s : synonyms) {
            Pattern p = Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(normalize(s)));
            if (p.matcher(folded).find()) {
                return true;
            }
        }
        return false;
    }

    private static CvCheckReport.AtsCheck contact(String text) {
        boolean email = EMAIL.matcher(text).find();
        boolean phone = hasPhone(text);
        // Değerler kasten detaya yazılmaz; yalnızca hangisinin eksik olduğu söylenir.
        String detail;
        if (email && phone) {
            detail = "E-posta ve telefon bulundu.";
        } else if (!email && !phone) {
            detail = "E-posta ve telefon bulunamadı.";
        } else {
            detail = email ? "Telefon bulunamadı." : "E-posta bulunamadı.";
        }
        return new CvCheckReport.AtsCheck("CONTACT_INFO", "İletişim bilgisi", email && phone, detail);
    }

    private static boolean hasPhone(String text) {
        if (PHONE_TR.matcher(text).find()) {
            return true;
        }
        Matcher m = PHONE_INTL.matcher(text);
        while (m.find()) {
            if (m.group().chars().filter(Character::isDigit).count() >= 10) {
                return true;
            }
        }
        return false;
    }

    private static CvCheckReport.AtsCheck images(PdfService.ExtractedPdf pdf) {
        boolean has = false;
        try (PDDocument document = Loader.loadPDF(pdf.bytes())) {
            for (PDPage page : document.getPages()) {
                if (hasImage(page.getResources())) {
                    has = true;
                    break;
                }
            }
        } catch (IOException e) {
            throw new PdfProcessingException("PDF dosyası bozuk veya okunamıyor.", e);
        }
        String detail = has ? "Sayfalarda görsel var; ATS görseldeki metni okuyamaz." : "Sayfalarda görsel yok.";
        return new CvCheckReport.AtsCheck("IMAGES", "Görsel", !has, detail);
    }

    private static boolean hasImage(PDResources resources) throws IOException {
        if (resources == null) {
            return false;
        }
        for (COSName name : resources.getXObjectNames()) {
            PDXObject x = resources.getXObject(name);
            if (x instanceof PDImageXObject) {
                return true;
            }
        }
        return false;
    }

    private static CvCheckReport.AtsCheck specialChars(String text) {
        // Özel kullanım alanı: ikon yazı tiplerinden gelen, ATS'nin okuyamadığı karakterler.
        boolean found = text.chars().anyMatch(c -> c >= 0xE000 && c <= 0xF8FF);
        String detail = found ? "Metinde ikon/özel karakter var; ATS bunları okuyamayabilir."
                : "Özel karakter yok.";
        return new CvCheckReport.AtsCheck("SPECIAL_CHARS", "Özel karakter ve ikon", !found, detail);
    }

    /**
     * Büyük/küçük harf ve aksan duyarsız katlama: NFD ile ayrıştırılıp birleşen işaretler silinir (ş→s, ğ→g, ç→c,
     * ö→o, ü→u, İ→i), noktasız "ı" da "i" sayılır; boşluklar teke indirilir. Böylece ASCII yazılmış "Egitim" ile
     * "Eğitim" aynı olur.
     */
    private static String normalize(String s) {
        String decomposed = Normalizer.normalize(AiResponseValidator.foldCase(s), Normalizer.Form.NFD);
        String stripped = COMBINING_MARKS.matcher(decomposed).replaceAll("").replace('ı', 'i');
        return WHITESPACE.matcher(stripped).replaceAll(" ");
    }
}
