package com.example.aihire.service;

import com.example.aihire.exception.BadRequestException;
import com.example.aihire.exception.PdfProcessingException;
import com.example.aihire.exception.UnsupportedFileTypeException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * CV PDF'lerini doğrular ve içlerinden metin çıkarır (spesifikasyon Bölüm 6.8).
 * <ul>
 *   <li>Dosya türü uzantıya veya {@code Content-Type}'a değil, ilk baytlara ({@code %PDF-}) bakılarak belirlenir;
 *       istemcinin gönderdiği bu bilgiler kolayca sahtelenebilir → uymayanlar 415.</li>
 *   <li>En fazla 5MB ve 10 sayfa; şifreli PDF'ler reddedilir → 422.</li>
 *   <li>Çıkarılan metin 200 karakterden kısaysa PDF büyük ihtimalle taranmış bir görüntüdür → 422.</li>
 *   <li>Metin normalize edilir ve dosya içeriğinin SHA-256 özeti hesaplanır (aynı PDF'in aynı ilana ikinci kez
 *       yüklenmesini {@code cv_hash} ile yakalamak için).</li>
 * </ul>
 */
@Service
public class PdfService {

    public static final long MAX_FILE_BYTES = 5L * 1024 * 1024;
    public static final int MAX_PAGES = 10;
    public static final int MIN_TEXT_LENGTH = 200;

    private static final byte[] PDF_MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    /** Satır sonu ve sekme dışındaki kontrol karakterleri (PDF'lerden sıkça çöp karakter olarak gelir). */
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\\n\\t]]");
    /** Görünmez biçim karakterleri (sıfır genişlikli boşluk, BOM vb.). */
    private static final Pattern FORMAT_CHARS = Pattern.compile("\\p{Cf}");
    private static final Pattern HORIZONTAL_SPACES = Pattern.compile("[ \\t\\u00A0]+");
    private static final Pattern SPACES_AROUND_NEWLINE = Pattern.compile(" *\\n *");
    private static final Pattern MANY_NEWLINES = Pattern.compile("\\n{3,}");

    /** Yüklenen dosyayı okuyup işler. */
    public ExtractedPdf extract(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("PDF dosyası boş veya gönderilmemiş.");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new PdfProcessingException("PDF dosyası en fazla 5MB olabilir.");
        }
        try {
            return extract(file.getBytes());
        } catch (IOException e) {
            throw new PdfProcessingException("Yüklenen dosya okunamadı.", e);
        }
    }

    /**
     * PDF baytlarını doğrular, metni çıkarır ve özetini hesaplar.
     *
     * @throws UnsupportedFileTypeException dosya PDF değilse (415)
     * @throws PdfProcessingException       şifreli, çok uzun, bozuk veya metinsiz PDF (422)
     */
    public ExtractedPdf extract(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new BadRequestException("PDF dosyası boş.");
        }
        if (bytes.length > MAX_FILE_BYTES) {
            throw new PdfProcessingException("PDF dosyası en fazla 5MB olabilir.");
        }
        if (!startsWithPdfMagic(bytes)) {
            throw new UnsupportedFileTypeException("Yalnızca PDF dosyaları kabul edilir.");
        }

        String rawText;
        int pageCount;
        try (PDDocument document = Loader.loadPDF(bytes)) {
            // Boş kullanıcı şifresiyle açılabilen ama sahibi tarafından şifrelenmiş PDF'ler de reddedilir
            if (document.isEncrypted()) {
                throw new PdfProcessingException("Şifreli PDF dosyaları desteklenmiyor. Şifresiz bir PDF yükleyin.");
            }
            pageCount = document.getNumberOfPages();
            if (pageCount > MAX_PAGES) {
                throw new PdfProcessingException("PDF en fazla " + MAX_PAGES + " sayfa olabilir (yüklenen: " + pageCount + ").");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            // Çok sütunlu CV'lerde metnin okunma sırasına yakın çıkması için konuma göre sıralanır
            stripper.setSortByPosition(true);
            rawText = stripper.getText(document);
        } catch (InvalidPasswordException e) {
            throw new PdfProcessingException("Şifreli PDF dosyaları desteklenmiyor. Şifresiz bir PDF yükleyin.", e);
        } catch (IOException e) {
            throw new PdfProcessingException("PDF dosyası bozuk veya okunamıyor.", e);
        }

        String text = normalize(rawText);
        if (text.length() < MIN_TEXT_LENGTH) {
            throw new PdfProcessingException(
                    "PDF taranmış görüntü içeriyor olabilir; metin seçilebilir bir PDF yükleyin.");
        }
        return new ExtractedPdf(text, sha256Hex(bytes), pageCount, bytes);
    }

    /**
     * Metni sadeleştirir: kontrol ve görünmez karakterleri siler, yatay boşlukları teke indirir,
     * satır sonlarını korur (bölüm yapısı AI için anlamlıdır) ama art arda 2'den fazla boş satırı kısaltır.
     */
    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String result = text.replace("\r\n", "\n").replace('\r', '\n');
        result = FORMAT_CHARS.matcher(result).replaceAll("");
        result = CONTROL_CHARS.matcher(result).replaceAll(" ");
        result = HORIZONTAL_SPACES.matcher(result).replaceAll(" ");
        result = SPACES_AROUND_NEWLINE.matcher(result).replaceAll("\n");
        result = MANY_NEWLINES.matcher(result).replaceAll("\n\n");
        return result.strip();
    }

    /** Dosya içeriğinin SHA-256 özeti (64 karakter, küçük harf hex) — cv_hash kolonuna yazılır. */
    public static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            // Her Java sürümünde SHA-256 bulunmak zorundadır; buraya gelinmez
            throw new IllegalStateException(e);
        }
    }

    private static boolean startsWithPdfMagic(byte[] bytes) {
        if (bytes.length < PDF_MAGIC.length) {
            return false;
        }
        for (int i = 0; i < PDF_MAGIC.length; i++) {
            if (bytes[i] != PDF_MAGIC[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * İşlenmiş PDF.
     *
     * @param text      normalize edilmiş metin (maskelenmemiş; veritabanında saklanır)
     * @param sha256    dosya içeriğinin özeti
     * @param pageCount sayfa sayısı
     * @param bytes     orijinal dosya (depolamaya yazılmak üzere)
     */
    public record ExtractedPdf(String text, String sha256, int pageCount, byte[] bytes) {

        /** Kişisel veri içeren metin ve büyük bayt dizisi loglara düşmesin diye. */
        @Override
        public String toString() {
            return "ExtractedPdf[sha256=" + sha256 + ", pageCount=" + pageCount + ", textLength=" + text.length() + "]";
        }
    }
}
