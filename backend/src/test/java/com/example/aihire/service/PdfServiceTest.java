package com.example.aihire.service;

import com.example.aihire.exception.BadRequestException;
import com.example.aihire.exception.PdfProcessingException;
import com.example.aihire.exception.UnsupportedFileTypeException;
import com.example.aihire.support.TestPdfs;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * PdfService testleri (Bölüm 6.8): magic byte, sayfa sınırı, şifre, taranmış PDF, normalizasyon ve özet.
 */
class PdfServiceTest {

    private final PdfService service = new PdfService();

    @Test
    @DisplayName("Geçerli PDF'ten metin çıkarılır; özet 64 karakterlik hex ve içerikle değişir")
    void extractsText() {
        byte[] bytes = TestPdfs.pdf(2, TestPdfs.SAMPLE_CV);

        PdfService.ExtractedPdf result = service.extract(bytes);

        assertThat(result.text()).contains("Spring Boot").contains("Siparis yonetim sistemi");
        assertThat(result.pageCount()).isEqualTo(2);
        assertThat(result.sha256()).matches("[0-9a-f]{64}").isEqualTo(PdfService.sha256Hex(bytes));
        assertThat(service.extract(TestPdfs.pdf(1, TestPdfs.SAMPLE_CV + "\nEk satir")).sha256()).isNotEqualTo(result.sha256());
        assertThat(result.toString()).doesNotContain("Spring Boot");
    }

    @Test
    @DisplayName("Uzantısı .pdf olsa bile içeriği PDF olmayan dosya 415")
    void rejectsNonPdf() {
        MockMultipartFile fake = new MockMultipartFile("file", "cv.pdf", "application/pdf",
                "Bu aslinda bir metin dosyasi".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> service.extract(fake)).isInstanceOf(UnsupportedFileTypeException.class);
    }

    @Test
    @DisplayName("Boş dosya 400")
    void rejectsEmpty() {
        assertThatThrownBy(() -> service.extract(new MockMultipartFile("file", new byte[0])))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("10 sayfadan uzun PDF 422")
    void rejectsTooManyPages() {
        assertThatThrownBy(() -> service.extract(TestPdfs.pdf(11, TestPdfs.SAMPLE_CV)))
                .isInstanceOf(PdfProcessingException.class)
                .hasMessageContaining("10 sayfa");
    }

    @Test
    @DisplayName("Şifreli PDF (açma şifreli veya yalnızca sahip şifreli) 422")
    void rejectsEncrypted() {
        assertThatThrownBy(() -> service.extract(TestPdfs.encryptedPdf("acma-sifresi")))
                .isInstanceOf(PdfProcessingException.class).hasMessageContaining("Şifreli");
        assertThatThrownBy(() -> service.extract(TestPdfs.encryptedPdf("")))
                .isInstanceOf(PdfProcessingException.class).hasMessageContaining("Şifreli");
    }

    @Test
    @DisplayName("Metni olmayan (taranmış) PDF anlaşılır mesajla 422")
    void rejectsScanned() {
        assertThatThrownBy(() -> service.extract(TestPdfs.pdf(1, null)))
                .isInstanceOf(PdfProcessingException.class)
                .hasMessage("PDF taranmış görüntü içeriyor olabilir; metin seçilebilir bir PDF yükleyin.");
    }

    @Test
    @DisplayName("Bozuk PDF 422")
    void rejectsCorrupt() {
        assertThatThrownBy(() -> service.extract("%PDF-1.7 bozuk icerik".getBytes(StandardCharsets.US_ASCII)))
                .isInstanceOf(PdfProcessingException.class);
    }

    @Test
    @DisplayName("Normalizasyon: kontrol karakterleri ve fazla boşluklar temizlenir, satır yapısı korunur")
    void normalizes() {
        String raw = "Ad\u0000 Soyad\r\n\r\n\r\n\r\nJava   \t Spring​ Boot  \n  Docker";

        assertThat(PdfService.normalize(raw)).isEqualTo("Ad Soyad\n\nJava Spring Boot\nDocker");
    }
}
