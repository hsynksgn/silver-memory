package com.example.aihire.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.List;

/**
 * Bellek içi önbellek (Caffeine), her cache için ayrı TTL ile.
 * <p>
 * Kurallar:
 * <ul>
 *   <li>Yalnızca DTO cache'lenir, entity ASLA cache'lenmez (lazy ilişkiler cache'ten okunduğunda
 *       {@code LazyInitializationException} oluşur ve entity'ler değiştirilebilir nesnelerdir).</li>
 *   <li>Burada tanımlı olmayan bir cache adı kullanılamaz ({@code getCache} null döner);
 *       yazım hatası sessizce yeni bir cache oluşturmaz.</li>
 *   <li>Geçersiz kılma ({@code @CacheEvict}) kuralları:
 *     <ul>
 *       <li>{@link #JOB_DETAILS}: ilan güncellendiğinde / kapatıldığında / açıldığında</li>
 *       <li>{@link #JOB_STATS}: ilana başvuru eklendiğinde, analiz bittiğinde, durum değiştiğinde</li>
 *       <li>{@link #RECOMMENDED_JOBS}: adayın profil CV'si değiştiğinde (anahtar: kullanıcı id)</li>
 *     </ul>
 *   </li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@EnableCaching
public class CacheConfig {

    /** İlan detayı ({@code JobPostingResponse}), anahtar: ilan id. */
    public static final String JOB_DETAILS = "jobDetails";
    /** İlan istatistikleri ({@code JobStatsResponse}), anahtar: ilan id. */
    public static final String JOB_STATS = "jobStats";
    /** Adaya önerilen ilanlar ({@code List<RecommendedJobResponse>}), anahtar: kullanıcı id. */
    public static final String RECOMMENDED_JOBS = "recommendedJobs";

    static final Duration JOB_DETAILS_TTL = Duration.ofMinutes(10);
    static final Duration JOB_STATS_TTL = Duration.ofMinutes(2);
    static final Duration RECOMMENDED_JOBS_TTL = Duration.ofMinutes(5);

    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager();
        // DTO'lar hiçbir zaman null değildir; null cache'lemek hataları gizler
        manager.setAllowNullValues(false);
        // Boş liste: dinamik cache oluşturmayı kapatır (yalnızca aşağıda kaydedilenler kullanılabilir)
        manager.setCacheNames(List.of());
        manager.registerCustomCache(JOB_DETAILS, build(JOB_DETAILS_TTL, 1_000));
        manager.registerCustomCache(JOB_STATS, build(JOB_STATS_TTL, 1_000));
        manager.registerCustomCache(RECOMMENDED_JOBS, build(RECOMMENDED_JOBS_TTL, 10_000));
        return manager;
    }

    private static com.github.benmanes.caffeine.cache.Cache<Object, Object> build(Duration ttl, long maxSize) {
        return Caffeine.newBuilder()
                .expireAfterWrite(ttl)
                .maximumSize(maxSize)
                .recordStats()
                .build();
    }
}
