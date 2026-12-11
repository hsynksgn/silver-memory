package com.example.aihire.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * {@code @Async} metotlar (CV analizi, toplu yükleme) için sınırlı bir iş parçacığı havuzu.
 * <p>
 * Havuz bilerek küçük tutulur: Gemini zaten en fazla 4 eşzamanlı çağrıya izin verir
 * ({@code gemini.max-concurrency}); fazla iş kuyrukta bekler. Kuyruk da dolarsa
 * {@code TaskRejectedException} fırlar ve istemciye 503 (SERVICE_BUSY) döner;
 * HTTP isteğini işleyen thread'e iş yaptırılmaz (202 yanıtının gecikmemesi için).
 * <p>
 * Bean ayrıca "taskExecutor" adını taşır; böylece isim belirtilmeden yazılan {@code @Async}
 * da aynı havuzu kullanır.
 */
@Configuration(proxyBeanMethods = false)
@EnableAsync
public class AsyncConfig implements AsyncConfigurer {

    /** {@code @Async(AsyncConfig.ANALYSIS_EXECUTOR)} ile açıkça seçilebilir. */
    public static final String ANALYSIS_EXECUTOR = "analysisExecutor";

    static final int CORE_POOL_SIZE = 4;
    static final int MAX_POOL_SIZE = 8;
    static final int QUEUE_CAPACITY = 200;

    private static final Logger log = LoggerFactory.getLogger(AsyncConfig.class);

    @Bean(name = {ANALYSIS_EXECUTOR, "taskExecutor"})
    public ThreadPoolTaskExecutor analysisExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(CORE_POOL_SIZE);
        executor.setMaxPoolSize(MAX_POOL_SIZE);
        executor.setQueueCapacity(QUEUE_CAPACITY);
        executor.setThreadNamePrefix("analysis-");
        // Kapanışta yarım kalan analizlerin bitmesi için kısa bir süre beklenir
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        return executor;
    }

    /**
     * Dönüş tipi void olan {@code @Async} metotlardaki yakalanmamış hatalar burada loglanır.
     * Parametreler (CV metni, e-posta vb. kişisel veri içerebilir) loga YAZILMAZ.
     */
    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return (ex, method, params) -> log.error("Asenkron görev hatası: {}.{}",
                method.getDeclaringClass().getSimpleName(), method.getName(), ex);
    }
}
