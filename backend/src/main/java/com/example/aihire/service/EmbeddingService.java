package com.example.aihire.service;

import com.example.aihire.config.AiProperties;
import com.example.aihire.config.GeminiProperties;
import com.example.aihire.enums.AiOperation;
import com.example.aihire.exception.AiResponseValidationException;
import com.example.aihire.service.GeminiApiModels.EmbedContentResponse;
import com.example.aihire.util.VectorUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Metinleri 768 boyutlu, L2 normalize edilmiş vektörlere çevirir (Bölüm 6.1).
 * <ul>
 *   <li>Görev tipi: kaydedilen ilan/CV için {@code RETRIEVAL_DOCUMENT}, arama anında sorgu tarafında
 *       {@code RETRIEVAL_QUERY}. Model iki tarafı farklı optimize eder; doğru tip benzerlik kalitesini artırır.</li>
 *   <li>Modelin giriş sınırı ~2048 token olduğu için metin {@value #MAX_CHARS} karaktere kırpılır.
 *       İlan metni en bilgilendirici kısım önde olacak şekilde kurulur (başlık → yetkinlikler → açıklama).</li>
 *   <li>768'e indirgenmiş vektörler normalize edilmeden kaydedilmez (kosinüs benzerliğinin tutarlı olması için).</li>
 *   <li>Mock modda metindeki kelimelerin hash'lerinden deterministik vektör üretilir: ortak kelimesi çok olan
 *       metinler birbirine yakın vektörler alır, böylece öneri ve havuz araması internetsiz denenebilir.</li>
 * </ul>
 */
@Service
public class EmbeddingService {

    /** ~2048 token'a karşılık gelen kaba karakter sınırı. */
    public static final int MAX_CHARS = 8_000;

    /** Gemini embedding görev tipleri. */
    public enum TaskType {
        RETRIEVAL_DOCUMENT,
        RETRIEVAL_QUERY
    }

    private final GeminiClient client;
    private final AiCallLogger callLogger;
    private final GeminiProperties properties;
    private final boolean mockEnabled;

    public EmbeddingService(GeminiClient client, AiCallLogger callLogger, GeminiProperties properties,
                            AiProperties aiProperties) {
        this.client = client;
        this.callLogger = callLogger;
        this.properties = properties;
        this.mockEnabled = aiProperties.mockEnabled();
    }

    /** Kaydedilecek belge (ilan, CV) için vektör. Arka plan işlerinde çağrılır; süre sınırı yoktur. */
    public float[] embedDocument(String text) {
        return embed(text, TaskType.RETRIEVAL_DOCUMENT, AiDeadline.none());
    }

    /**
     * Arama sorgusu için vektör. Kullanıcının beklediği isteklerde (profil CV'si, yetenek havuzu) çağrıldığı için
     * yeniden denemeler {@code gemini.sync-deadline} sınırını aşamaz.
     */
    public float[] embedQuery(String text) {
        return embed(text, TaskType.RETRIEVAL_QUERY, AiDeadline.forUserRequest(properties));
    }

    private float[] embed(String text, TaskType taskType, AiDeadline deadline) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Boş metin vektöre çevrilemez");
        }
        String input = truncate(text.strip());
        if (mockEnabled) {
            return mockEmbedding(input);
        }

        String model = properties.embedding().model();
        Map<String, Object> body = Map.of(
                "model", "models/" + model,
                "content", Map.of("parts", List.of(Map.of("text", input))),
                "taskType", taskType.name(),
                "outputDimensionality", properties.embedding().dimensions());

        CallStats stats = new CallStats(deadline);
        long start = System.nanoTime();
        boolean success = false;
        try {
            EmbedContentResponse response = client.embedContent(model, body, stats);
            float[] values = response == null || response.embedding() == null ? null : response.embedding().values();
            if (values == null || values.length != VectorUtils.DIMENSIONS) {
                throw new AiResponseValidationException("Embedding yanıtı " + VectorUtils.DIMENSIONS + " boyutlu değil.");
            }
            float[] normalized = VectorUtils.normalize(values);
            success = true;
            return normalized;
        } catch (RestClientException e) {
            throw GeminiService.toExternal(e);
        } catch (IllegalArgumentException e) {
            // Sıfır vektör normalize edilemez
            throw new AiResponseValidationException("Embedding yanıtı geçersiz (sıfır vektör).");
        } finally {
            callLogger.record(AiOperation.EMBEDDING, model, null, null,
                    (System.nanoTime() - start) / 1_000_000, success, stats);
        }
    }

    /**
     * İlanın embedding metni: başlık + aranan yetkinlikler + açıklama.
     * En bilgilendirici kısımlar önde olduğu için kırpma yalnızca açıklamanın sonunu keser.
     */
    public static String jobText(JobContext job) {
        return (job.title() == null ? "" : job.title()) + "\n"
                + "Aranan yetkinlikler: " + String.join(", ", job.requiredSkills()) + "\n"
                + (job.description() == null ? "" : job.description());
    }

    static String truncate(String text) {
        return text.length() > MAX_CHARS ? text.substring(0, MAX_CHARS) : text;
    }

    /**
     * Deterministik sahte vektör ("feature hashing"): her kelime ve ardışık kelime çifti, hash'ine göre
     * bir boyuta +1 / -1 ekler; sonuç normalize edilir. Aynı metin → aynı vektör; ortak kelime → yakın vektör.
     */
    static float[] mockEmbedding(String text) {
        float[] vector = new float[VectorUtils.DIMENSIONS];
        String[] tokens = text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}+#]+");
        String previous = null;
        boolean any = false;
        for (String token : tokens) {
            if (token.isEmpty()) {
                continue;
            }
            addFeature(vector, token, 1.0f);
            if (previous != null) {
                addFeature(vector, previous + " " + token, 0.5f);
            }
            previous = token;
            any = true;
        }
        if (!any) {
            // Harf/rakam içermeyen metin: tüm metnin hash'i tek özellik olur (sıfır vektör oluşmasın)
            addFeature(vector, text, 1.0f);
        }
        return VectorUtils.normalize(vector);
    }

    private static void addFeature(float[] vector, String feature, float weight) {
        long hash = fnv1a64(feature);
        int index = (int) Math.floorMod(hash, (long) vector.length);
        float sign = ((hash >>> 40) & 1L) == 0 ? 1f : -1f;
        vector[index] += sign * weight;
    }

    /** JVM'den bağımsız, sabit bir hash (String.hashCode'dan daha iyi dağılır). */
    private static long fnv1a64(String value) {
        long hash = 0xcbf29ce484222325L;
        for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
            hash ^= (b & 0xff);
            hash *= 0x100000001b3L;
        }
        return hash;
    }
}
