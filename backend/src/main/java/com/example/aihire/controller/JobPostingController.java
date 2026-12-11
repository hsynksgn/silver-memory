package com.example.aihire.controller;

import com.example.aihire.dto.request.CreateJobRequest;
import com.example.aihire.dto.request.JobSearchCriteria;
import com.example.aihire.dto.request.UpdateJobRequest;
import com.example.aihire.dto.request.UpdateJobStatusRequest;
import com.example.aihire.dto.response.JobPostingResponse;
import com.example.aihire.dto.response.JobStatsResponse;
import com.example.aihire.dto.response.PageResponse;
import com.example.aihire.dto.response.RecommendedJobResponse;
import com.example.aihire.dto.response.RecruiterJobResponse;
import com.example.aihire.dto.response.TalentPoolCandidateDto;
import com.example.aihire.security.UserPrincipal;
import com.example.aihire.service.JobPostingService;
import com.example.aihire.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

/**
 * İş ilanları, semantik öneri ve yetenek havuzu (Bölüm 8, İş İlanları).
 * <p>
 * Liste ve detay herkese açıktır; detayda kapalı ilan yalnızca sahibine gösterilir. Diğer uçlarda rol
 * {@code @PreAuthorize} ile, kayıt sahipliği servis katmanında ({@code OwnershipGuard}) kontrol edilir.
 */
@RestController
@RequestMapping("/api/jobs")
@Tag(name = "İş ilanları")
public class JobPostingController {

    private final JobPostingService jobPostingService;
    private final UserService userService;

    public JobPostingController(JobPostingService jobPostingService, UserService userService) {
        this.jobPostingService = jobPostingService;
        this.userService = userService;
    }

    /** Aktif ilanlar; başlık, şirket, yetkinlik ve azami deneyim filtreleriyle. */
    @GetMapping
    @Operation(summary = "Aktif ilanları ara")
    public PageResponse<JobPostingResponse> search(@RequestParam(required = false) String title,
                                                   @RequestParam(required = false) String company,
                                                   @RequestParam(required = false) String skill,
                                                   @RequestParam(required = false) @Min(value = 0, message = "Deneyim negatif olamaz") Integer maxExperience,
                                                   Pageable pageable) {
        return jobPostingService.search(new JobSearchCriteria(title, company, skill, maxExperience), pageable);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "İK'nın kendi ilanları (başvuru sayılarıyla)")
    public PageResponse<RecruiterJobResponse> mine(@AuthenticationPrincipal UserPrincipal principal, Pageable pageable) {
        return jobPostingService.myJobs(principal, pageable);
    }

    /** Profil CV'sine en uygun ilk 5 aktif ilan; profil CV'si yoksa 422. */
    @GetMapping("/recommended")
    @PreAuthorize("hasRole('CANDIDATE')")
    @Operation(summary = "Önerilen ilanlar")
    public List<RecommendedJobResponse> recommended(@AuthenticationPrincipal UserPrincipal principal) {
        return userService.recommendedJobs(principal.id());
    }

    /**
     * İlan detayı. Uç herkese açıktır: giriş yapılmamışsa {@code principal} null gelir (anonim kullanıcı
     * {@link UserPrincipal} değildir) ve kapalı ilan 404 döner.
     */
    @GetMapping("/{id}")
    @Operation(summary = "İlan detayı")
    public JobPostingResponse get(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        return jobPostingService.getJob(id, principal);
    }

    @PostMapping
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "Yeni ilan")
    public ResponseEntity<JobPostingResponse> create(@AuthenticationPrincipal UserPrincipal principal,
                                                     @Valid @RequestBody CreateJobRequest request) {
        JobPostingResponse created = jobPostingService.create(principal, request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri()).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "İlanı güncelle")
    public JobPostingResponse update(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal,
                                     @Valid @RequestBody UpdateJobRequest request) {
        return jobPostingService.update(id, principal, request);
    }

    /** İlanı kapatır ({@code {"active": false}}) veya yeniden açar. */
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "İlanı kapat / aç")
    public JobPostingResponse updateStatus(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal,
                                           @Valid @RequestBody UpdateJobStatusRequest request) {
        return jobPostingService.updateStatus(id, principal, request.active());
    }

    @GetMapping("/{id}/stats")
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "İlan istatistikleri")
    public JobStatsResponse stats(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        return jobPostingService.stats(id, principal);
    }

    /** Rıza vermiş aday havuzundan ilana en yakın adaylar (varsayılan 20, en fazla 50). */
    @GetMapping("/{id}/matching-candidates")
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "Yetenek havuzunda eşleşen adaylar")
    public List<TalentPoolCandidateDto> matchingCandidates(
            @PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false)
            @Min(value = 1, message = "limit en az 1 olmalıdır")
            @Max(value = 50, message = "limit en fazla 50 olabilir") Integer limit) {
        return jobPostingService.matchingCandidates(id, principal, limit);
    }
}
