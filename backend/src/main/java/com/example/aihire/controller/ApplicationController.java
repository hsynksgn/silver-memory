package com.example.aihire.controller;

import com.example.aihire.dto.request.ApplicationSearchCriteria;
import com.example.aihire.dto.request.UpdateApplicationStatusRequest;
import com.example.aihire.dto.response.AiAnalysisResult;
import com.example.aihire.dto.response.ApplicationDetailResponse;
import com.example.aihire.dto.response.ApplicationResponse;
import com.example.aihire.dto.response.BatchUploadResponse;
import com.example.aihire.dto.response.CandidateComparisonDto;
import com.example.aihire.dto.response.PageResponse;
import com.example.aihire.enums.ApplicationSource;
import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.security.UserPrincipal;
import com.example.aihire.service.ApplicationService;
import com.example.aihire.service.BatchUploadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Başvurular, toplu yükleme ve hızlı analiz (Bölüm 8, Başvurular).
 * <p>
 * Analiz arka planda yapılır: başvuru ve toplu yükleme {@code 202 Accepted} döner, sonuç SSE ile gelir.
 */
@RestController
@RequestMapping("/api/applications")
@Tag(name = "Başvurular")
public class ApplicationController {

    private final ApplicationService applicationService;
    private final BatchUploadService batchUploadService;

    public ApplicationController(ApplicationService applicationService, BatchUploadService batchUploadService) {
        this.applicationService = applicationService;
        this.batchUploadService = batchUploadService;
    }

    /** İlana PDF CV ile başvuru; başvuru PROCESSING olarak döner, analiz bitince SSE gelir. */
    @PostMapping(path = "/apply", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasRole('CANDIDATE')")
    @Operation(summary = "İlana başvur")
    public ApplicationResponse apply(@AuthenticationPrincipal UserPrincipal principal,
                                     @RequestParam Long jobId,
                                     @RequestParam("file") MultipartFile file) {
        return applicationService.apply(principal, jobId, file);
    }

    /** İK'nın toplu CV yüklemesi (1–15 PDF); rıza beyanı zorunlu. Dosyalar arka planda tek tek işlenir. */
    @PostMapping(path = "/batch-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "Toplu CV yükle")
    public BatchUploadResponse batchUpload(@AuthenticationPrincipal UserPrincipal principal,
                                           @RequestParam Long jobId,
                                           @RequestParam(name = "files", required = false) List<MultipartFile> files,
                                           @RequestParam(defaultValue = "false") boolean consentDeclared) {
        return batchUploadService.upload(principal, jobId, files == null ? List.of() : files, consentDeclared);
    }

    /** Kayıt bırakmayan anlık uyum analizi (dışarıdan kopyalanan ilan metni + PDF). */
    @PostMapping(path = "/quick-analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('CANDIDATE', 'RECRUITER')")
    @Operation(summary = "Hızlı dış ilan analizi")
    public AiAnalysisResult quickAnalyze(@AuthenticationPrincipal UserPrincipal principal,
                                         @RequestParam @NotBlank(message = "İlan metni boş olamaz")
                                         @Size(max = 10000, message = "İlan metni en fazla 10.000 karakter olabilir")
                                         String jobText,
                                         @RequestParam("file") MultipartFile file) {
        return applicationService.quickAnalyze(principal, jobText, file);
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('CANDIDATE')")
    @Operation(summary = "Başvurularım")
    public PageResponse<ApplicationResponse> my(@AuthenticationPrincipal UserPrincipal principal, Pageable pageable) {
        return applicationService.myApplications(principal, pageable);
    }

    /** İK: kendi ilanlarındaki başvurular, filtrelerle. */
    @GetMapping
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "İlanlarımdaki başvurular")
    public PageResponse<ApplicationResponse> search(@AuthenticationPrincipal UserPrincipal principal,
                                                    @RequestParam(required = false) Long jobId,
                                                    @RequestParam(required = false) ApplicationStatus status,
                                                    @RequestParam(required = false)
                                                    @Min(value = 0, message = "minScore 0-100 arasında olmalıdır")
                                                    @Max(value = 100, message = "minScore 0-100 arasında olmalıdır")
                                                    Integer minScore,
                                                    @RequestParam(required = false) ApplicationSource source,
                                                    Pageable pageable) {
        return applicationService.search(principal, new ApplicationSearchCriteria(jobId, status, minScore, source), pageable);
    }

    /** Karşılaştırma matrisi: ilandaki ANALYZED / SHORTLISTED adaylar. */
    @GetMapping("/compare")
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "Aday karşılaştırma matrisi")
    public List<CandidateComparisonDto> compare(@AuthenticationPrincipal UserPrincipal principal, @RequestParam Long jobId) {
        return applicationService.compare(jobId, principal);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Başvuru detayı")
    public ApplicationDetailResponse detail(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        return applicationService.getDetail(id, principal);
    }

    /** Orijinal PDF; dosya adı Türkçe karakter içerebileceği için RFC 5987 (UTF-8) ile gönderilir. */
    @GetMapping("/{id}/cv")
    @Operation(summary = "CV PDF'ini indir")
    public ResponseEntity<byte[]> downloadCv(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        ApplicationService.CvFile cv = applicationService.downloadCv(id, principal);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(cv.fileName(), StandardCharsets.UTF_8).build().toString())
                // Tarayıcı içeriği PDF dışında bir şey olarak yorumlamasın
                .header("X-Content-Type-Options", "nosniff")
                .body(cv.content());
    }

    /** İK kararı: SHORTLISTED veya REJECTED. */
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "Başvuru kararı")
    public ApplicationResponse updateStatus(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal,
                                            @Valid @RequestBody UpdateApplicationStatusRequest request) {
        return applicationService.updateStatus(id, principal, request.status());
    }

    /** FAILED başvuruyu yeniden analize gönderir (en fazla 3 deneme). */
    @PostMapping("/{id}/reanalyze")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Yeniden analiz")
    public ApplicationResponse reanalyze(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        return applicationService.reanalyze(id, principal);
    }

    @PatchMapping("/{id}/withdraw")
    @PreAuthorize("hasRole('CANDIDATE')")
    @Operation(summary = "Başvuruyu geri çek")
    public ApplicationResponse withdraw(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        return applicationService.withdraw(id, principal);
    }
}
