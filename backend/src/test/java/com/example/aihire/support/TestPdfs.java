package com.example.aihire.support;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Testler için bellekte PDF üretir (repoya ikili test dosyası eklemeye gerek kalmaz).
 * Standart Helvetica yazı tipi Türkçe karakterleri desteklemediği için metinler ASCII yazılır.
 */
public final class TestPdfs {

    /** 200 karakter sınırını rahatça aşan örnek CV metni. */
    public static final String SAMPLE_CV = """
            Ayse Yilmaz
            Backend Developer
            E-posta: ayse@example.com Telefon: 0532 123 45 67
            Deneyim: 4 yil Java ve Spring Boot ile mikroservis gelistirme.
            Proje: Siparis yonetim sistemi - Spring Boot, PostgreSQL, Docker, Kafka kullanildi.
            Proje: Odeme entegrasyonu - REST API, Redis cache, JUnit testleri.
            Yetkinlikler: Java, Spring Boot, PostgreSQL, Docker, Git, REST""";

    private TestPdfs() {
    }

    /** Her sayfasına verilen metni yazan PDF; metin null ise sayfalar boştur (taranmış PDF benzeri). */
    public static byte[] pdf(int pages, String text) {
        try (PDDocument document = new PDDocument()) {
            fill(document, pages, text);
            return save(document);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Tek sayfasında metin ve küçük bir görsel bulunan PDF (ATS görsel kontrolü testi için). */
    public static byte[] imagePdf(String text) {
        try (PDDocument document = new PDDocument()) {
            fill(document, 1, text);
            BufferedImage image = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
            PDImageXObject xObject = LosslessFactory.createFromImage(document, image);
            try (PDPageContentStream stream = new PDPageContentStream(
                    document, document.getPage(0), PDPageContentStream.AppendMode.APPEND, true)) {
                stream.drawImage(xObject, 400, 600, 50, 50);
            }
            return save(document);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Kullanıcı şifresi verilmişse açmak için şifre gerekir; boşsa yalnızca sahip şifresiyle korunur. */
    public static byte[] encryptedPdf(String userPassword) {
        try (PDDocument document = new PDDocument()) {
            fill(document, 1, SAMPLE_CV);
            StandardProtectionPolicy policy = new StandardProtectionPolicy("sahip-sifresi", userPassword, new AccessPermission());
            policy.setEncryptionKeyLength(128);
            document.protect(policy);
            return save(document);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void fill(PDDocument document, int pages, String text) throws IOException {
        PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        for (int i = 0; i < pages; i++) {
            PDPage page = new PDPage();
            document.addPage(page);
            if (text == null) {
                continue;
            }
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                stream.beginText();
                stream.setFont(font, 10);
                stream.newLineAtOffset(40, 740);
                for (String line : text.split("\n")) {
                    stream.showText(line);
                    stream.newLineAtOffset(0, -14);
                }
                stream.endText();
            }
        }
    }

    private static byte[] save(PDDocument document) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        document.save(out);
        return out.toByteArray();
    }
}
