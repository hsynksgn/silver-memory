package com.example.aihire.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * {@code Authorization: Bearer <token>} header'ındaki JWT'yi doğrulayıp kullanıcıyı güvenlik bağlamına koyar.
 * <p>
 * Davranış:
 * <ul>
 *   <li>Header yoksa: hiçbir şey yapılmaz; herkese açık uçlar çalışır, korumalı uçlar 401 döner.</li>
 *   <li>Token geçersiz / süresi dolmuş / kullanıcı silinmiş: kimlik doğrulanmaz → korumalı uçta 401.</li>
 *   <li>Token geçerli: kullanıcı veritabanından güncel rolüyle yüklenir (rol değiştiyse eski token eski rolü taşımaz).</li>
 * </ul>
 * Bu sınıf bilerek Spring bean'i DEĞİLDİR: bean olsaydı Spring Boot onu servlet zincirine de
 * otomatik ekler ve filtre iki kez çalışırdı. {@code SecurityConfig} içinde oluşturulur.
 * <p>
 * Not: JWT asla URL'den okunmaz; SSE için ayrı tek kullanımlık ticket mekanizması vardır.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;

    public JwtAuthenticationFilter(JwtService jwtService, CustomUserDetailsService userDetailsService) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            jwtService.parseUserId(token)
                    .flatMap(userDetailsService::loadUserById)
                    .ifPresent(principal -> authenticate(principal, request));
        }
        chain.doFilter(request, response);
    }

    private void authenticate(UserPrincipal principal, HttpServletRequest request) {
        // Şifre hash'i güvenlik bağlamına konmaz (credentials = null)
        UsernamePasswordAuthenticationToken authentication =
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
    }
}
