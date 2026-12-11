package com.example.aihire.controller;

import com.example.aihire.support.AbstractServiceIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Uçtan uca HTTP akışı: gerçek uygulama bağlamı, güvenlik zinciri, veritabanı ve arka plan analizi (mock AI).
 * Kayıt → ilan → başvuru → analiz → İK kararı → mülakat → hesap silme; JSON gövdeleri gerçek istemcinin
 * göreceği biçimde doğrulanır.
 */
@AutoConfigureMockMvc
class ApiFlowIntegrationTest extends AbstractServiceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Kayıt → ilan → başvuru (202) → analiz → karar → mülakat → silme; sahiplik 404, çift cevap 409")
    void fullFlow() throws Exception {
        String recruiter = register("ik@example.com", "RECRUITER");
        String candidate = register("aday@example.com", "CANDIDATE");
        String otherRecruiter = register("baska@example.com", "RECRUITER");

        long jobId = id(mockMvc.perform(post("/api/jobs").header(HttpHeaders.AUTHORIZATION, recruiter)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title":"Java Developer","companyName":"Firma","description":"Spring Boot ve PostgreSQL",
                                 "requiredSkills":["Java","Spring Boot","PostgreSQL"],"minExperienceYears":1}
                                """))
                .andExpect(status().isCreated()));
        mockMvc.perform(get("/api/jobs").param("skill", "java"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(jobId))
                .andExpect(jsonPath("$.size").value(20));

        long applicationId = id(mockMvc.perform(multipart("/api/applications/apply").file(cvFile("cv.pdf", "1"))
                        .param("jobId", String.valueOf(jobId)).header(HttpHeaders.AUTHORIZATION, candidate))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PROCESSING")));
        awaitAnalysisIdle();

        mockMvc.perform(get("/api/applications/{id}", applicationId).header(HttpHeaders.AUTHORIZATION, candidate))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ANALYZED"))
                .andExpect(jsonPath("$.aiMatchScore").isNumber())
                .andExpect(jsonPath("$.careerRoadmap.length()").value(4))
                // CV metni ve vektör yanıtta yer almaz
                .andExpect(jsonPath("$.cvRawText").doesNotExist())
                .andExpect(jsonPath("$.cvEmbedding").doesNotExist());
        mockMvc.perform(get("/api/applications/{id}", applicationId).header(HttpHeaders.AUTHORIZATION, otherRecruiter))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        mockMvc.perform(get("/api/applications/{id}/cv", applicationId).header(HttpHeaders.AUTHORIZATION, recruiter))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));
        mockMvc.perform(patch("/api/applications/{id}/status", applicationId).header(HttpHeaders.AUTHORIZATION, recruiter)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHORTLISTED"));

        long sessionId = id(mockMvc.perform(post("/api/interviews/start/{id}", applicationId)
                        .header(HttpHeaders.AUTHORIZATION, candidate))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.turns[0].difficulty").value("MEDIUM")));
        String answer = "{\"turnNumber\":1,\"answer\":\"İndeks ve önbellek kullanarak sorgu süresini düşürdüm.\",\"timeSpentSeconds\":40}";
        mockMvc.perform(post("/api/interviews/{id}/answer", sessionId).header(HttpHeaders.AUTHORIZATION, candidate)
                        .contentType(MediaType.APPLICATION_JSON).content(answer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.evaluatedTurn.aiScore").isNumber())
                .andExpect(jsonPath("$.nextTurn.turnNumber").value(2));
        mockMvc.perform(post("/api/interviews/{id}/answer", sessionId).header(HttpHeaders.AUTHORIZATION, candidate)
                        .contentType(MediaType.APPLICATION_JSON).content(answer))
                .andExpect(status().isConflict());
        // Paylaşılmamış rapor İK'ya görünmez
        mockMvc.perform(get("/api/interviews/{id}", sessionId).header(HttpHeaders.AUTHORIZATION, recruiter))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/users/me/data-export").header(HttpHeaders.AUTHORIZATION, candidate))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applications.length()").value(1))
                .andExpect(jsonPath("$.interviewSessions.length()").value(1))
                .andExpect(jsonPath("$.user.password").doesNotExist());
        mockMvc.perform(delete("/api/users/me").header(HttpHeaders.AUTHORIZATION, candidate))
                .andExpect(status().isNoContent());
        // Silinen kullanıcının token'ı artık geçersiz
        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, candidate))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/applications").param("jobId", String.valueOf(jobId)).header(HttpHeaders.AUTHORIZATION, recruiter))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @DisplayName("Gizli kolona veya bilinmeyen alana göre sıralama 400; kapalı ilan sahibine görünür, başkasına 404")
    void sortingAndClosedJobVisibility() throws Exception {
        String recruiter = register("ik@example.com", "RECRUITER");
        long jobId = id(mockMvc.perform(post("/api/jobs").header(HttpHeaders.AUTHORIZATION, recruiter)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title":"Java","companyName":"Firma","description":"Açıklama","requiredSkills":["Java"],"minExperienceYears":0}
                                """))
                .andExpect(status().isCreated()));

        mockMvc.perform(get("/api/jobs").param("sort", "recruiter.password"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        mockMvc.perform(get("/api/jobs").param("sort", "title,desc")).andExpect(status().isOk());

        mockMvc.perform(patch("/api/jobs/{id}/status", jobId).header(HttpHeaders.AUTHORIZATION, recruiter)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get("/api/jobs/{id}", jobId)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/jobs/{id}", jobId).header(HttpHeaders.AUTHORIZATION, recruiter)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Giriş: doğru şifre token döner ve token korumalı uçta çalışır; yanlış şifre ve bilinmeyen e-posta aynı 401")
    void login() throws Exception {
        register("aday@example.com", "CANDIDATE");

        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ADAY@example.com\",\"password\":\"Sifre1234\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.role").value("CANDIDATE"))
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + JsonPath.read(response, "$.token")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("aday@example.com"));

        // Hangi e-postanın kayıtlı olduğu sızdırılmaz: iki durumda da aynı kod ve mesaj
        String wrongPassword = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"aday@example.com\",\"password\":\"Yanlis1234\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andReturn().getResponse().getContentAsString();
        String unknownEmail = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"yok@example.com\",\"password\":\"Sifre1234\"}"))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(JsonPath.<String>read(unknownEmail, "$.message"))
                .isEqualTo(JsonPath.<String>read(wrongPassword, "$.message"));
    }

    private String register(String email, String role) throws Exception {
        String body = """
                {"fullName":"Test Kullanıcı","email":"%s","password":"Sifre1234","role":"%s","kvkkConsent":true,"talentPoolConsent":false}
                """.formatted(email, role);
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(response, "$.token");
    }

    private static long id(ResultActions result) throws Exception {
        Number id = JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }
}
