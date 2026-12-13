package com.example.aihire.service;

import com.example.aihire.dto.response.CvCheckAiResult.JobKeyword;
import com.example.aihire.dto.response.CvCheckReport.AtsCheck;
import com.example.aihire.dto.response.CvCheckReport.KeywordMatch;
import com.example.aihire.enums.RequirementImportance;
import com.example.aihire.support.TestPdfs;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** {@link AtsInspector} biçim kontrolleri, anahtar kelime araması ve puan formülü testleri. */
class AtsInspectorTest {

    private static final String GOOD_CV = """
            Ayşe Yılmaz
            ayse@example.com
            0532 123 45 67
            Deneyim
            Java geliştirici
            Eğitim
            Bilgisayar Mühendisliği
            Yetenekler
            Java, Spring""";

    private final AtsInspector inspector = new AtsInspector();

    private static PdfService.ExtractedPdf pdf(int pages, String text) {
        return new PdfService.ExtractedPdf(text, "x", pages, TestPdfs.pdf(pages, "Deneyim"));
    }

    private static AtsCheck check(List<AtsCheck> checks, String key) {
        return checks.stream().filter(c -> c.key().equals(key)).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("İki sayfalık, başlıklı ve iletişim bilgili CV tüm biçim kontrollerinden geçer")
    void ikiSayfalikBasliklariVeIletisimiOlanCvTumBicimKontrollerindenGecer() {
        List<AtsCheck> checks = inspector.inspect(pdf(2, GOOD_CV));

        assertThat(checks).hasSize(6);
        assertThat(checks).allMatch(AtsCheck::passed);
    }

    @Test
    @DisplayName("Üç sayfa uzunluk kontrolünden kalır")
    void ucSayfaUzunlukKontrolundenKalir() {
        AtsCheck c = check(inspector.inspect(pdf(3, GOOD_CV)), "PAGE_COUNT");

        assertThat(c.passed()).isFalse();
        assertThat(c.detail()).contains("3 sayfa");
    }

    @Test
    @DisplayName("Eksik başlık detayda adlandırılır")
    void eksikBaslikDetaydaAdlandirilir() {
        AtsCheck c = check(inspector.inspect(pdf(1, "Eğitim\nBilgisayar")), "SECTION_HEADINGS");

        assertThat(c.passed()).isFalse();
        assertThat(c.detail()).contains("Deneyim").contains("Yetenek");
    }

    @ParameterizedTest(name = "{0} → {1} bulunur")
    @CsvSource({
            "EGITIM, Eğitim",
            "Egitim Bilgileri, Eğitim",
            "Mesleki Deneyim, Deneyim",
            "Profesyonel Deneyim, Deneyim",
            "Professional Experience, Deneyim",
            "İş Tecrübesi, Deneyim",
            "Teknik Yetenekler, Yetenek",
            "Key Skills, Yetenek"})
    @DisplayName("Nitelikli, ASCII yazılmış ve büyük harfli başlıklar tanınır")
    void nitelikliVeAsciiBasliklarTaninir(String heading, String category) {
        AtsCheck c = check(inspector.inspect(pdf(1, "Ad Soyad\n" + heading + "\nAyrıntı")), "SECTION_HEADINGS");

        assertThat(c.detail()).startsWith("Eksik başlık").doesNotContain(category);
    }

    @Test
    @DisplayName("İçinde \"deneyim\" geçen uzun cümle başlık sayılmaz")
    void deneyimGecenUzunCumleBaslikSayilmaz() {
        String cv = "Yazılım alanında beş yıllık deneyimim var ve ekip çalışmasına yatkınım.\nEğitim\nYetenekler";
        AtsCheck c = check(inspector.inspect(pdf(1, cv)), "SECTION_HEADINGS");

        assertThat(c.passed()).isFalse();
        assertThat(c.detail()).isEqualTo("Eksik başlık: Deneyim.");
    }

    @Test
    @DisplayName("İletişim değeri detaya yazılmaz")
    void iletisimDegeriDetayaYazilmaz() {
        AtsCheck c = check(inspector.inspect(pdf(1, GOOD_CV)), "CONTACT_INFO");

        assertThat(c.passed()).isTrue();
        assertThat(c.detail()).doesNotContain("ayse@example.com").doesNotContain("0532").doesNotContain("123 45");
        AtsCheck eksik = check(inspector.inspect(pdf(1, "Deneyim\nayse@example.com")), "CONTACT_INFO");
        assertThat(eksik.passed()).isFalse();
        assertThat(eksik.detail()).doesNotContain("ayse@example.com");
    }

    @Test
    @DisplayName("Tarih aralığı, TC kimlik no ve satırlara bölünmüş rakamlar telefon sayılmaz")
    void telefonOlmayanRakamDizileriTelefonSayilmaz() {
        for (String junk : List.of("09.2018 - 06.2022", "2018 2019 2020", "52345678901", "0532 123\n45 67 89",
                "12345678901")) {
            AtsCheck c = check(inspector.inspect(pdf(1, "Deneyim\nayse@example.com\n" + junk)), "CONTACT_INFO");
            assertThat(c.passed()).as(junk).isFalse();
        }
    }

    @Test
    @DisplayName("Türkiye ve uluslararası telefon biçimleri tanınır")
    void telefonBicimleriTanir() {
        for (String phone : List.of("+90 532 123 45 67", "0532 123 45 67", "(0532) 123-4567", "05321234567",
                "0212 123 45 67", "(0212) 123 45 67", "0 (212) 123 45 67",
                "+49 170 1234567")) {
            AtsCheck c = check(inspector.inspect(pdf(1, "Deneyim\nayse@example.com\n" + phone)), "CONTACT_INFO");
            assertThat(c.passed()).as(phone).isTrue();
        }
    }

    @Test
    @DisplayName("Görselli PDF görsel kontrolünden kalır")
    void gorselliPdfGorselKontrolundenKalir() {
        PdfService.ExtractedPdf withImage = new PdfService.ExtractedPdf(GOOD_CV, "x", 1, TestPdfs.imagePdf("Deneyim"));

        AtsCheck c = check(inspector.inspect(withImage), "IMAGES");

        assertThat(c.passed()).isFalse();
        assertThat(c.detail()).contains("ATS görseldeki metni okuyamaz");
        assertThat(check(inspector.inspect(pdf(1, GOOD_CV)), "IMAGES").passed()).isTrue();
    }

    @Test
    @DisplayName("Özel kullanım alanı karakteri yakalanır")
    void ozelKullanimAlaniKarakteriYakalanir() {
        AtsCheck c = check(inspector.inspect(pdf(1, GOOD_CV + "\n\uE000 Telefon")), "SPECIAL_CHARS");

        assertThat(c.passed()).isFalse();
    }

    @Test
    @DisplayName("Anahtar kelime birebir ve Türkçe harf duyarsız aranır")
    void anahtarKelimeBirebirVeTurkceHarfDuyarsizAranir() {
        String cv = "Deneyim: İLETİŞİM becerisi, PostgreSQL ve JavaScript";
        List<KeywordMatch> m = inspector.matchKeywords(cv, List.of(
                new JobKeyword("iletişim", RequirementImportance.REQUIRED),
                new JobKeyword("Postgres", RequirementImportance.REQUIRED),
                new JobKeyword("Java", RequirementImportance.PREFERRED),
                new JobKeyword("PostgreSQL", RequirementImportance.PREFERRED)));

        assertThat(m).extracting(KeywordMatch::found).containsExactly(true, false, false, true);
    }

    @Test
    @DisplayName("Anahtar kelime Türkçe karakterden bağımsız aranır, kelime sınırı korunur")
    void anahtarKelimeTurkceKarakterdenBagimsizAranir() {
        String cv = "Yazilim Testi ve gomulu sistemler; İLETISIM becerisi, JavaScript, CI/CD";
        List<KeywordMatch> m = inspector.matchKeywords(cv, List.of(
                new JobKeyword("Yazılım Testi", RequirementImportance.REQUIRED),
                new JobKeyword("Gömülü Sistemler", RequirementImportance.REQUIRED),
                new JobKeyword("iletişim", RequirementImportance.PREFERRED),
                new JobKeyword("Java", RequirementImportance.PREFERRED)));

        assertThat(m).extracting(KeywordMatch::found).containsExactly(true, true, true, false);
    }

    @Test
    @DisplayName("Kapsam zorunlu anahtar kelimeyi iki kat sayar")
    void kapsamZorunluyuIkiKatSayar() {
        List<KeywordMatch> m = List.of(
                new KeywordMatch("a", RequirementImportance.REQUIRED, true),
                new KeywordMatch("b", RequirementImportance.PREFERRED, false));

        assertThat(AtsInspector.keywordCoverage(m)).isEqualTo(67);
    }

    @Test
    @DisplayName("ATS puanı formülü")
    void atsPuaniFormulu() {
        List<AtsCheck> checks = List.of(
                new AtsCheck("A", "a", true, ""), new AtsCheck("B", "b", true, ""), new AtsCheck("C", "c", true, ""),
                new AtsCheck("D", "d", false, ""), new AtsCheck("E", "e", false, ""), new AtsCheck("F", "f", false, ""));

        assertThat(AtsInspector.atsScore(50, checks)).isEqualTo(50);
    }
}
