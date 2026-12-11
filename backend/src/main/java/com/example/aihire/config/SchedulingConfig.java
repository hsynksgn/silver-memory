package com.example.aihire.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * {@code @Scheduled} görevlerini etkinleştirir: SSE heartbeat (25 sn), süresi dolan mülakat
 * oturumlarının kapatılması ve KVKK veri saklama temizliği (günlük). Görevler Faz 4 servislerindedir.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class SchedulingConfig {
}
