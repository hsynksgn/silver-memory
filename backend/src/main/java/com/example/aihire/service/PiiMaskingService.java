package com.example.aihire.service;

import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CV metnini yapay zekâya göndermeden önce kişisel verileri maskeler (spesifikasyon Bölüm 6.4).
 * <p>
 * Amaç iki yönlüdür: kişisel verinin dışarıdaki servise gitmesini azaltmak ve modelin değerlendirmeyi
 * iletişim/kimlik bilgileri yerine yetkinliklere dayandırmasını sağlamak (önyargı azaltma).
 * <table>
 *   <caption>Maskeleme kuralları</caption>
 *   <tr><td>e-posta</td><td>[EMAIL]</td></tr>
 *   <tr><td>TC kimlik no (11 hane, sağlama doğrulamalı)</td><td>[TCKN]</td></tr>
 *   <tr><td>telefon (10–13 hane)</td><td>[TELEFON]</td></tr>
 *   <tr><td>"Adres:" satırı, mahalle/cadde içeren veya numaralı "sokak" satırları</td><td>[ADRES]</td></tr>
 *   <tr><td>"Doğum tarihi:" sonrasındaki tarih</td><td>[DOĞUM_TARİHİ]</td></tr>
 *   <tr><td>sosyal medya / profil bağlantıları, GitHub kullanıcı profili</td><td>[URL]</td></tr>
 * </table>
 * GitHub/GitLab depo bağlantıları ({@code github.com/kullanici/proje}) ve portföy siteleri teknik bağlam
 * olarak korunur. Maskelenmemiş orijinal metin yalnızca veritabanında kalır.
 * <p>
 * Sınırlılık: Serbest metin CV'lerde tam anonimleştirme garanti edilemez (örn. adın metin içinde geçmesi);
 * bu yüzden son karar her zaman insana bırakılır.
 */
@Service
public class PiiMaskingService {

    public static final String EMAIL = "[EMAIL]";
    public static final String PHONE = "[TELEFON]";
    public static final String TCKN = "[TCKN]";
    public static final String ADDRESS = "[ADRES]";
    public static final String BIRTH_DATE = "[DOĞUM_TARİHİ]";
    public static final String URL = "[URL]";

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

    /** Şema ile ya da "www." ile başlayan bağlantılar; sondaki noktalama işaretleri dahil edilmez. */
    private static final Pattern URL_PATTERN =
            Pattern.compile("(?i)\\b(?:https?://|www\\.)[^\\s<>\"]+[^\\s<>\".,;:!?)\\]]");

    /** Ayrıca şemasız yazılan sosyal medya bağlantıları (örn. "linkedin.com/in/ad-soyad"). */
    private static final Pattern BARE_SOCIAL_PATTERN = Pattern.compile(
            "(?i)\\b(?:[a-z]{2,3}\\.)?(?:linkedin\\.com|facebook\\.com|instagram\\.com|twitter\\.com|x\\.com|"
                    + "tiktok\\.com|youtube\\.com|medium\\.com/@)[^\\s<>\"]*");

    /** Kişiyi tanımlayan sosyal medya / profil alan adları. */
    private static final Pattern SOCIAL_HOSTS = Pattern.compile(
            "(?i)(?:^|\\.)(linkedin\\.com|facebook\\.com|fb\\.com|instagram\\.com|twitter\\.com|x\\.com|tiktok\\.com|"
                    + "youtube\\.com|t\\.me|wa\\.me|medium\\.com|behance\\.net|dribbble\\.com)$");

    /** Kod barındırma siteleri: kullanıcı profili maskelenir, depo bağlantısı korunur. */
    private static final Pattern CODE_HOSTS = Pattern.compile("(?i)(?:^|\\.)(github\\.com|gitlab\\.com|bitbucket\\.org)$");

    private static final Pattern ELEVEN_DIGITS = Pattern.compile("(?<!\\d)[1-9]\\d{10}(?!\\d)");

    /** Telefon adayı: rakamla başlayıp biten, arada boşluk / tire / nokta / parantez olabilen dizi. */
    private static final Pattern PHONE_CANDIDATE =
            Pattern.compile("(?<![\\w\\[])(?:\\+|\\(\\+?)?\\d[\\d\\s().-]{7,20}\\d(?![\\w\\]])");

    private static final String DATE = "\\d{1,2}\\s*[./-]\\s*\\d{1,2}\\s*[./-]\\s*\\d{2,4}"
            + "|\\d{1,2}\\s+\\p{L}+\\s+\\d{4}";
    private static final Pattern BIRTH_DATE_PATTERN = Pattern.compile(
            "(?iU)(do[gğ]um\\s*tarihi|d\\.\\s*tarihi|date\\s+of\\s+birth|birth\\s*date|dob)(\\s*[:\\-]?\\s*)(" + DATE + ")");

    /** "Adres:" / "Address:" etiketli satır: etiket korunur, değeri maskelenir. */
    private static final Pattern ADDRESS_LABEL_LINE =
            Pattern.compile("(?imU)^(\\s*(?:ev\\s+)?adres(?:i)?|\\s*address)(\\s*[:\\-]\\s*).+$");

    /** Etiketsiz ama açıkça adres olan satırlar (mahalle, cadde, bulvar, apartman, kapı no, "sok." kısaltması). */
    private static final Pattern ADDRESS_WORDS_LINE = Pattern.compile(
            "(?imU)^.*\\b(?:mah\\.|mahallesi|cad\\.|caddesi|sok\\.|sokağı|bulvarı|blv\\.|apt\\.|apartmanı|"
                    + "daire\\s*:?\\s*\\d+|kapı\\s*no)(?!\\p{L}).*$");  // "mah." gibi noktayla bitenlerde \b çalışmaz

    /**
     * "Sokak" kelimesi tek başına adres kanıtı değildir ("Sokak hayvanları için mobil uygulama" bir proje
     * açıklamasıdır); yalnızca aynı satırda bir numara da varsa ("Gül Sokak No: 5") adres sayılır.
     */
    private static final Pattern STREET_WITH_NUMBER_LINE = Pattern.compile(
            "(?imU)^(?=.*\\d).*\\bsokak(?!\\p{L}).*$");

    /** IPv4 adresi (her bölüm 0-255): 10-12 haneli olabildiği için telefon sanılmasın. */
    private static final Pattern IPV4 = Pattern.compile(
            "(?:(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)\\.){3}(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)");

    /**
     * Metindeki kişisel verileri maskeler.
     *
     * @param text ham CV metni ({@code null} ise boş metin döner)
     */
    public String mask(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        // Sıra önemlidir: e-posta ve URL'ler önce maskelenir ki içlerindeki rakamlar telefon sanılmasın;
        // TCKN telefondan önce gelir çünkü 11 haneli numara telefon desenine de uyar.
        String result = EMAIL_PATTERN.matcher(text).replaceAll(EMAIL);
        result = maskUrls(result);
        result = BARE_SOCIAL_PATTERN.matcher(result).replaceAll(URL);
        result = BIRTH_DATE_PATTERN.matcher(result).replaceAll("$1$2" + Matcher.quoteReplacement(BIRTH_DATE));
        result = maskTckn(result);
        result = maskPhones(result);
        result = ADDRESS_LABEL_LINE.matcher(result).replaceAll("$1$2" + Matcher.quoteReplacement(ADDRESS));
        result = ADDRESS_WORDS_LINE.matcher(result).replaceAll(Matcher.quoteReplacement(ADDRESS));
        result = STREET_WITH_NUMBER_LINE.matcher(result).replaceAll(Matcher.quoteReplacement(ADDRESS));
        return result;
    }

    /**
     * Metindeki ilk e-posta adresi (İK yüklemelerinde adayın iletişim adresini CV'den çıkarmak için,
     * Senaryo 1.2). Bulunamazsa boş.
     */
    public static java.util.Optional<String> findFirstEmail(String text) {
        if (text == null) {
            return java.util.Optional.empty();
        }
        Matcher matcher = EMAIL_PATTERN.matcher(text);
        return matcher.find() ? java.util.Optional.of(matcher.group().toLowerCase(Locale.ROOT)) : java.util.Optional.empty();
    }

    private static String maskUrls(String text) {
        Matcher matcher = URL_PATTERN.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String url = matcher.group();
            matcher.appendReplacement(sb, Matcher.quoteReplacement(shouldMaskUrl(url) ? URL : url));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    /** Sosyal medya bağlantısı veya kod sitesindeki kullanıcı profili (depo olmadan) maskelenir. */
    static boolean shouldMaskUrl(String url) {
        String withoutScheme = url.replaceFirst("(?i)^https?://", "").replaceFirst("(?i)^www\\.", "");
        int slash = withoutScheme.indexOf('/');
        String host = (slash < 0 ? withoutScheme : withoutScheme.substring(0, slash)).toLowerCase(Locale.ROOT);
        String path = slash < 0 ? "" : withoutScheme.substring(slash + 1);
        if (SOCIAL_HOSTS.matcher(host).find()) {
            return true;
        }
        if (CODE_HOSTS.matcher(host).find()) {
            // "github.com/kullanici" → profil (maskele); "github.com/kullanici/proje" → depo (koru)
            String[] segments = path.split("[/?#]");
            long nonEmpty = java.util.Arrays.stream(segments).filter(s -> !s.isBlank()).count();
            return nonEmpty < 2;
        }
        return false;
    }

    private static String maskTckn(String text) {
        Matcher matcher = ELEVEN_DIGITS.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String digits = matcher.group();
            matcher.appendReplacement(sb, Matcher.quoteReplacement(isValidTckn(digits) ? TCKN : digits));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    /**
     * TC kimlik numarası sağlama algoritması; rastgele 11 haneli sayıların (örn. sipariş no)
     * yanlışlıkla maskelenmesini azaltır.
     */
    static boolean isValidTckn(String value) {
        if (value == null || !value.matches("[1-9]\\d{10}")) {
            return false;
        }
        int[] d = value.chars().map(c -> c - '0').toArray();
        int odd = d[0] + d[2] + d[4] + d[6] + d[8];
        int even = d[1] + d[3] + d[5] + d[7];
        int tenth = Math.floorMod(odd * 7 - even, 10);
        int eleventh = (odd + even + d[9]) % 10;
        return d[9] == tenth && d[10] == eleventh;
    }

    /**
     * 10–13 haneli numaralar telefon sayılır. Daha kısa diziler (sürüm numaraları) ve daha uzunlar,
     * ayrıca tarih aralıkları ve IP adresleri maskelenmez.
     */
    private static String maskPhones(String text) {
        Matcher matcher = PHONE_CANDIDATE.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String candidate = matcher.group();
            long digitCount = candidate.chars().filter(Character::isDigit).count();
            boolean isPhone = digitCount >= 10 && digitCount <= 13
                    && !looksLikeDates(candidate)
                    && !IPV4.matcher(candidate.strip()).matches();
            matcher.appendReplacement(sb, Matcher.quoteReplacement(isPhone ? PHONE : candidate));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    /**
     * Rakam grupları yalnızca yıllardan (19xx / 20xx) ve en fazla 2 haneli gün/ay değerlerinden oluşuyorsa,
     * en az bir yıl da içeriyorsa dizi tarih (aralığı) sayılır: "2015 - 2019", "03.2021 - 06.2023",
     * "01.09.2019 - 2023". Deneyim süresi yapay zekâ değerlendirmesi için gereklidir, maskelenmemelidir.
     * Telefonlarda 3 haneli alan/operatör kodu ("532", "212") bulunduğundan bu kural onlara uymaz.
     */
    static boolean looksLikeDates(String candidate) {
        boolean hasYear = false;
        for (String group : candidate.strip().split("\\D+")) {
            if (group.isEmpty()) {
                continue;
            }
            boolean year = group.length() == 4 && (group.startsWith("19") || group.startsWith("20"));
            if (year) {
                hasYear = true;
            } else if (group.length() > 2) {
                return false;
            }
        }
        return hasYear;
    }
}
