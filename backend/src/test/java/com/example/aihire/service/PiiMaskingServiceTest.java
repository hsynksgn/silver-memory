package com.example.aihire.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kişisel veri maskeleme testleri (Bölüm 6.4).
 */
class PiiMaskingServiceTest {

    private final PiiMaskingService service = new PiiMaskingService();

    @Test
    @DisplayName("E-posta ve farklı biçimlerde telefon numaraları maskelenir")
    void emailAndPhones() {
        String masked = service.mask("""
                ayse.yilmaz+cv@mail.com.tr
                Tel: +90 532 123 45 67
                0 (532) 123-45-67
                05321234567""");

        assertThat(masked).doesNotContain("ayse.yilmaz").doesNotContain("532");
        assertThat(masked).contains("[EMAIL]");
        assertThat(masked.split("\\[TELEFON\\]", -1)).hasSize(4);
    }

    @Test
    @DisplayName("Geçerli TCKN maskelenir; sağlaması tutmayan 11 haneli sayı TCKN sayılmaz")
    void tckn() {
        assertThat(PiiMaskingService.isValidTckn("10000000146")).isTrue();
        assertThat(PiiMaskingService.isValidTckn("12345678901")).isFalse();

        assertThat(service.mask("TC Kimlik No: 10000000146")).isEqualTo("TC Kimlik No: [TCKN]");
    }

    @Test
    @DisplayName("Yıl aralıkları, sürüm numaraları ve kısa sayılar maskelenmez")
    void keepsYearsAndVersions() {
        String text = "2019 - 2023 Yazılımcı, Java 21, Spring Boot 3.4.2, 2015-2019 2020-2023, 4 yıl deneyim";

        assertThat(service.mask(text)).isEqualTo(text);
    }

    @Test
    @DisplayName("Noktalı deneyim tarihleri telefon sanılmaz (deneyim süresi AI için gerekli)")
    void keepsDottedDateRanges() {
        String text = """
                Backend Developer 03.2021 - 06.2023
                Stajyer (09.2019-06.2020)
                Lisans 01.09.2015 - 2019
                Proje: 15.03.2022 – 20.11.2022""";

        assertThat(service.mask(text)).isEqualTo(text);
        assertThat(PiiMaskingService.looksLikeDates("03.2021 - 06.2023")).isTrue();
        assertThat(PiiMaskingService.looksLikeDates("0532 123 45 67")).isFalse();
        assertThat(PiiMaskingService.looksLikeDates("12 34 56 78 90")).isFalse();
    }

    @Test
    @DisplayName("IP adresi telefon sanılmaz; noktalı telefon yine maskelenir")
    void ipAddressIsNotPhone() {
        assertThat(service.mask("Sunucu: 192.168.100.200")).isEqualTo("Sunucu: 192.168.100.200");
        assertThat(service.mask("Tel: 532.123.45.67")).isEqualTo("Tel: [TELEFON]");
    }

    @Test
    @DisplayName("Numarasız 'sokak' geçen proje satırı korunur; numaralı sokak satırı adres sayılır")
    void streetNeedsNumber() {
        String project = "Sokak hayvanları için mobil uygulama geliştirdim (Flutter)";

        assertThat(service.mask(project)).isEqualTo(project);
        assertThat(service.mask("Gül Sokak No: 5 Çankaya")).isEqualTo("[ADRES]");
    }

    @Test
    @DisplayName("Doğum tarihi ve adres satırları maskelenir; etiketler korunur")
    void birthDateAndAddress() {
        String masked = service.mask("""
                Doğum Tarihi: 12.05.1998
                Adres: Atatürk Mah. Cumhuriyet Cad. No: 5 Kadıköy/İstanbul
                Bağdat Caddesi No 12 Daire: 3
                Deneyim: Java""");

        assertThat(masked).contains("Doğum Tarihi: [DOĞUM_TARİHİ]")
                .contains("Adres: [ADRES]")
                .doesNotContain("1998").doesNotContain("Kadıköy").doesNotContain("Bağdat")
                .contains("Deneyim: Java");
    }

    @Test
    @DisplayName("Sosyal medya ve GitHub profili maskelenir; GitHub depo bağlantısı ve portföy korunur")
    void urls() {
        String masked = service.mask("""
                https://www.linkedin.com/in/ayse-yilmaz
                linkedin.com/in/ayse-yilmaz
                https://github.com/ayseyilmaz
                https://github.com/ayseyilmaz/siparis-servisi.
                https://ayse.dev/projeler""");

        assertThat(masked).doesNotContain("linkedin").doesNotContain("github.com/ayseyilmaz\n");
        assertThat(masked).contains("https://github.com/ayseyilmaz/siparis-servisi.")
                .contains("https://ayse.dev/projeler");
        assertThat(masked.lines().filter(l -> l.equals("[URL]")).count()).isEqualTo(3);
    }

    @Test
    @DisplayName("Boş ve null metin güvenle işlenir")
    void emptyInput() {
        assertThat(service.mask(null)).isEmpty();
        assertThat(service.mask("")).isEmpty();
    }
}
