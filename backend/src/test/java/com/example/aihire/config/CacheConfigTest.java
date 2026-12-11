package com.example.aihire.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CacheConfig testleri: yalnızca tanımlı cache'ler vardır ve null değer saklanmaz.
 */
class CacheConfigTest {

    private final CacheManager cacheManager = new CacheConfig().cacheManager();

    @Test
    @DisplayName("Spesifikasyondaki üç cache tanımlıdır; bilinmeyen ad null döner (yazım hatası sessizce cache açmaz)")
    void onlyDeclaredCaches() {
        assertThat(cacheManager.getCacheNames())
                .containsExactlyInAnyOrder(CacheConfig.JOB_DETAILS, CacheConfig.JOB_STATS, CacheConfig.RECOMMENDED_JOBS);
        assertThat(cacheManager.getCache("jobDetail")).isNull();
    }

    @Test
    @DisplayName("Değer saklanıp okunur ve evict ile silinir; null değer reddedilir")
    void putGetEvict() {
        var cache = cacheManager.getCache(CacheConfig.JOB_STATS);
        cache.put(1L, "istatistik");
        assertThat(cache.get(1L, String.class)).isEqualTo("istatistik");

        cache.evict(1L);
        assertThat(cache.get(1L)).isNull();
        assertThatThrownBy(() -> cache.put(2L, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("TTL değerleri spesifikasyonla aynı")
    void ttls() {
        assertThat(CacheConfig.JOB_DETAILS_TTL).hasMinutes(10);
        assertThat(CacheConfig.JOB_STATS_TTL).hasMinutes(2);
        assertThat(CacheConfig.RECOMMENDED_JOBS_TTL).hasMinutes(5);
    }
}
