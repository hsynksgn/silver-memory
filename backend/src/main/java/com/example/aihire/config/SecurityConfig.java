package com.example.aihire.config;

import com.example.aihire.exception.ErrorCode;
import com.example.aihire.security.CustomUserDetailsService;
import com.example.aihire.security.JwtAuthenticationFilter;
import com.example.aihire.security.JwtService;
import com.example.aihire.security.RateLimitFilter;
import com.example.aihire.security.RateLimiter;
import com.example.aihire.security.SecurityErrorWriter;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.util.StringUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;

/**
 * Spring Security yapılandırması: stateless JWT, CORS, rate limit ve uç bazında erişim kuralları.
 * <p>
 * Filtre sırası: {@code CorsFilter → JwtAuthenticationFilter → RateLimitFilter → ... → AuthorizationFilter}
 * <p>
 * Erişim kuralları iki katmanlıdır:
 * <ol>
 *   <li><b>Burada (URL seviyesi):</b> hangi uçlar herkese açık, diğer her şey kimlik doğrulaması ister.</li>
 *   <li><b>Controller'da:</b> {@code @PreAuthorize("hasRole('RECRUITER')")} ile rol, {@code OwnershipGuard} ile
 *       kayıt sahipliği kontrol edilir.</li>
 * </ol>
 * Yanıtlar: token yok/geçersiz → 401 {@code UNAUTHORIZED}; rol yetersiz → 403 {@code ACCESS_DENIED};
 * başkasının kaydı → 404; kota aşımı → 429. Hepsi standart ErrorResponse biçimindedir.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    /** Swagger / OpenAPI adresleri (herkese açık). */
    private static final String[] API_DOCS = {"/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html"};

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   JwtService jwtService,
                                                   CustomUserDetailsService userDetailsService,
                                                   RateLimiter rateLimiter,
                                                   SecurityErrorWriter errorWriter,
                                                   AppProperties appProperties) throws Exception {
        JwtAuthenticationFilter jwtFilter = new JwtAuthenticationFilter(jwtService, userDetailsService);
        RateLimitFilter rateLimitFilter = new RateLimitFilter(rateLimiter, errorWriter, appProperties.rateLimit().enabled());

        http
                // JWT header'da taşındığı ve çerez kullanılmadığı için CSRF koruması gerekmez
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                // Sunucu tarafında oturum (HttpSession) tutulmaz; her istek kendi token'ını getirir
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, ex) ->
                                errorWriter.write(request, response, ErrorCode.UNAUTHORIZED))
                        .accessDeniedHandler((request, response, ex) ->
                                errorWriter.write(request, response, ErrorCode.ACCESS_DENIED)))
                .authorizeHttpRequests(auth -> auth
                        // Hata sayfası ve SSE'nin asenkron dispatch'leri ilk istekte zaten yetkilendirildi
                        .dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.ASYNC).permitAll()
                        .requestMatchers("/error").permitAll()
                        // CORS ön kontrol (preflight) istekleri token taşımaz
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // Kimlik
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                        // İlanlar: liste ve detay herkese açık; ama "mine" ve "recommended" kişiseldir.
                        // Sıra önemlidir: özel kurallar genel kuraldan ÖNCE yazılır.
                        .requestMatchers(HttpMethod.GET, "/api/jobs/mine", "/api/jobs/recommended").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/jobs", "/api/jobs/*").permitAll()
                        // SSE aboneliği JWT ile değil tek kullanımlık ticket ile doğrulanır (controller'da)
                        .requestMatchers(HttpMethod.GET, "/api/sse/subscribe").permitAll()
                        // Gözlemlenebilirlik ve dokümantasyon
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers(API_DOCS).permitAll()
                        // Geri kalan her şey (actuator/metrics dahil) giriş ister
                        .anyRequest().authenticated())
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(rateLimitFilter, JwtAuthenticationFilter.class);

        return http.build();
    }

    /**
     * CORS: yalnızca {@code CORS_ALLOWED_ORIGINS} içindeki adresler (web istemcisi) API'yi tarayıcıdan çağırabilir.
     * Çerez kullanılmadığı için {@code allowCredentials=false}.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(AppProperties appProperties) {
        List<String> origins = appProperties.cors().allowedOrigins().stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .toList();

        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE, HttpHeaders.ACCEPT,
                "Last-Event-ID", "X-Requested-With"));
        // İstemcinin JavaScript ile okuyabileceği yanıt header'ları
        config.setExposedHeaders(List.of(HttpHeaders.RETRY_AFTER, HttpHeaders.CONTENT_DISPOSITION, HttpHeaders.LOCATION));
        config.setAllowCredentials(false);
        config.setMaxAge(Duration.ofHours(1));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    /** Şifreler BCrypt ile hash'lenir (varsayılan maliyet 10). */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Girişte e-posta + şifre doğrulaması (AuthService kullanır). Kullanıcı bulunamadığında da
     * "yanlış şifre" ile aynı hata döner; böylece hangi e-postaların kayıtlı olduğu sızdırılmaz.
     */
    @Bean
    public AuthenticationManager authenticationManager(CustomUserDetailsService userDetailsService,
                                                       PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    @Bean
    public SecurityErrorWriter securityErrorWriter(JsonMapper jsonMapper) {
        return new SecurityErrorWriter(jsonMapper);
    }
}
