package com.example.aihire.service;

import com.example.aihire.config.CacheConfig;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Önbelleğe programatik erişim (Bölüm 6.9).
 * <p>
 * {@code @Cacheable}/{@code @CacheEvict} anotasyonları yerine kullanılır, çünkü:
 * <ul>
 *   <li>Anotasyonlar aynı sınıf içinden çağrıldığında (self-invocation) proxy devreye girmez ve sessizce çalışmaz.</li>
 *   <li>Temizleme commit'ten sonra yapılmalıdır ({@link AfterCommit}); aksi halde eşzamanlı bir okuma cache'i
 *       eski veriyle yeniden doldurabilir.</li>
 *   <li>Yükleyicinin fırlattığı iş hataları (örn. 422) sarmalanmadan olduğu gibi iletilir.</li>
 * </ul>
 * Yalnızca DTO'lar cache'lenir; entity cache'lenmez.
 */
@Component
public class CacheService {

    private final CacheManager cacheManager;

    public CacheService(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    /**
     * Değer cache'te varsa onu, yoksa yükleyicinin ürettiğini döner ve cache'e koyar.
     * Aynı anahtar için iki eşzamanlı istek iki kez yükleme yapabilir; bu kabul edilebilir (sonuç aynıdır).
     */
    @SuppressWarnings("unchecked")
    public <T> T getOrLoad(String cacheName, Object key, Supplier<T> loader) {
        Cache cache = cache(cacheName);
        Cache.ValueWrapper cached = cache.get(key);
        if (cached != null) {
            return (T) cached.get();
        }
        T value = Objects.requireNonNull(loader.get(), "Cache'e null değer konamaz");
        cache.put(key, value);
        return value;
    }

    /** Anahtarı commit sonrasında (transaction yoksa hemen) cache'ten siler. */
    public void evictAfterCommit(String cacheName, Object key) {
        AfterCommit.run(() -> cache(cacheName).evict(key));
    }

    /** İlan detayı ve istatistikleri. */
    public void evictJob(Long jobId) {
        evictAfterCommit(CacheConfig.JOB_DETAILS, jobId);
        evictAfterCommit(CacheConfig.JOB_STATS, jobId);
    }

    /** Cache'in tamamını commit sonrasında temizler (hangi anahtarların etkilendiği bilinmediğinde). */
    public void clearAfterCommit(String cacheName) {
        AfterCommit.run(() -> cache(cacheName).clear());
    }

    private Cache cache(String name) {
        Cache cache = cacheManager.getCache(name);
        if (cache == null) {
            // CacheConfig yalnızca bilinen cache'leri oluşturur; yanlış ad programlama hatasıdır
            throw new IllegalStateException("Tanımsız cache: " + name);
        }
        return cache;
    }
}
