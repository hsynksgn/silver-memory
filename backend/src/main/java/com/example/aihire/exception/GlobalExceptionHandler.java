package com.example.aihire.exception;

import com.example.aihire.dto.response.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.resilience.InvocationRejectedException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.http.converter.HttpMessageNotReadableException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Uygulamadaki tüm hataları tek noktada yakalayıp standart {@link ErrorResponse} biçimine çevirir.
 * <p>
 * Böylece controller ve servislerde try/catch yazmaya gerek kalmaz; istemci her hatada
 * aynı JSON yapısını alır. Beklenmeyen hatalarda iç ayrıntılar (stack trace, SQL vb.)
 * ASLA istemciye gönderilmez, yalnızca sunucu loguna yazılır.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // =====================================================================
    // Uygulamaya özgü hatalar
    // =====================================================================

    /** Rate limit aşımı: standart yanıta ek olarak Retry-After header'ı eklenir. */
    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ErrorResponse> handleRateLimit(RateLimitExceededException ex, HttpServletRequest request) {
        return ResponseEntity.status(ex.getStatus())
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body(ex.getErrorCode(), ex.getMessage(), request, List.of()));
    }

    /** ApiException'dan türeyen tüm iş hataları (404, 409, 422, 502 ...). */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiException(ApiException ex, HttpServletRequest request) {
        if (ex.getStatus().is5xxServerError()) {
            // Dış servis hataları izlenebilsin diye nedeniyle birlikte loglanır
            log.warn("{} {} -> {}: {}", request.getMethod(), request.getRequestURI(), ex.getErrorCode(), ex.getMessage(), ex);
        }
        return respond(ex.getErrorCode(), ex.getMessage(), request, List.of());
    }

    // =====================================================================
    // Validation hataları (400)
    // =====================================================================

    /** @Valid ile işaretlenmiş @RequestBody DTO'sundaki alan hataları. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleBodyValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<ErrorResponse.FieldError> fieldErrors = new ArrayList<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.add(new ErrorResponse.FieldError(error.getField(), error.getDefaultMessage()));
        }
        // Record üzerindeki @AssertTrue gibi nesne seviyesindeki (alan dışı) hatalar
        ex.getBindingResult().getGlobalErrors().forEach(error ->
                fieldErrors.add(new ErrorResponse.FieldError(error.getObjectName(), error.getDefaultMessage())));
        return respond(ErrorCode.VALIDATION_FAILED, null, request, fieldErrors);
    }

    /** @RequestParam / @PathVariable üzerindeki kısıtların (örn. @Min) ihlali. */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleMethodValidation(HandlerMethodValidationException ex, HttpServletRequest request) {
        List<ErrorResponse.FieldError> fieldErrors = new ArrayList<>();
        ex.getParameterValidationResults().forEach(result -> {
            String parameterName = result.getMethodParameter().getParameterName();
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                fieldErrors.add(new ErrorResponse.FieldError(parameterName, error.getDefaultMessage()));
            }
        });
        return respond(ErrorCode.VALIDATION_FAILED, null, request, fieldErrors);
    }

    /** Servis katmanında @Validated ile tetiklenen kısıt ihlalleri. */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(ConstraintViolationException ex, HttpServletRequest request) {
        List<ErrorResponse.FieldError> fieldErrors = ex.getConstraintViolations().stream()
                .map(v -> new ErrorResponse.FieldError(v.getPropertyPath().toString(), v.getMessage()))
                .toList();
        return respond(ErrorCode.VALIDATION_FAILED, null, request, fieldErrors);
    }

    // =====================================================================
    // Okunamayan / eksik istekler (400)
    // =====================================================================

    /** Bozuk JSON veya enum'a uymayan değer (örn. "role": "ADMIN"). */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex, HttpServletRequest request) {
        return respond(ErrorCode.MALFORMED_REQUEST, "İstek gövdesi okunamadı. JSON biçimini ve alan değerlerini kontrol edin.",
                request, List.of());
    }

    /** Zorunlu sorgu parametresi eksik (örn. ?jobId=). */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParam(MissingServletRequestParameterException ex, HttpServletRequest request) {
        return respond(ErrorCode.MALFORMED_REQUEST, "Zorunlu parametre eksik: " + ex.getParameterName(), request, List.of());
    }

    /** Multipart istekte zorunlu parça eksik (örn. PDF dosyası gönderilmemiş). */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ErrorResponse> handleMissingPart(MissingServletRequestPartException ex, HttpServletRequest request) {
        return respond(ErrorCode.MALFORMED_REQUEST, "Zorunlu dosya veya alan eksik: " + ex.getRequestPartName(), request, List.of());
    }

    /** Parametre yanlış tipte (örn. /api/jobs/abc -> id sayı olmalı). */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        return respond(ErrorCode.MALFORMED_REQUEST, "Geçersiz parametre değeri: " + ex.getName(), request, List.of());
    }

    // =====================================================================
    // HTTP seviyesindeki hatalar
    // =====================================================================

    /**
     * Bilinmeyen sıralama alanı (ör. {@code ?sort=yok}). Servisler zaten izin listesi uygular
     * ({@code SortWhitelist}); bu, listesiz kalan bir uç nokta için 500 yerine 400 dönen güvencedir.
     */
    @ExceptionHandler(PropertyReferenceException.class)
    public ResponseEntity<ErrorResponse> handlePropertyReference(PropertyReferenceException ex, HttpServletRequest request) {
        return respond(ErrorCode.BAD_REQUEST, "Geçersiz sıralama alanı: " + ex.getPropertyName(), request, List.of());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResource(NoResourceFoundException ex, HttpServletRequest request) {
        return respond(ErrorCode.RESOURCE_NOT_FOUND, "Adres bulunamadı.", request, List.of());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        return respond(ErrorCode.METHOD_NOT_ALLOWED, null, request, List.of());
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMediaType(HttpMediaTypeNotSupportedException ex, HttpServletRequest request) {
        return respond(ErrorCode.UNSUPPORTED_MEDIA_TYPE, "Desteklenmeyen içerik türü: " + ex.getContentType(), request, List.of());
    }

    /**
     * Accept başlığı JSON'u (veya uçun ürettiği türü) içermiyor, örn. {@code Accept: application/xml}.
     * Ayrı ele alınmazsa genel yakalayıcıya düşüp 500 dönerdi. Gövde yine JSON'dur (bkz. {@link #respond}).
     */
    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public ResponseEntity<ErrorResponse> handleNotAcceptable(HttpMediaTypeNotAcceptableException ex, HttpServletRequest request) {
        return respond(ErrorCode.NOT_ACCEPTABLE, null, request, List.of());
    }

    /**
     * Eksik zorunlu header/çerez gibi istek bağlama hataları (400). Daha özel alt sınıflar (örn. eksik parametre)
     * kendi handler'larına gider.
     */
    @ExceptionHandler(ServletRequestBindingException.class)
    public ResponseEntity<ErrorResponse> handleBinding(ServletRequestBindingException ex, HttpServletRequest request) {
        return respond(ErrorCode.MALFORMED_REQUEST, null, request, List.of());
    }

    /**
     * İstemci bağlantıyı kapattı (örn. SSE sekmesi kapandı) ve yanıt artık yazılamıyor. Bu normal bir durumdur:
     * hata logu ve yanıt üretilmez (yazmaya çalışmak yeni bir hataya yol açardı).
     */
    @ExceptionHandler(AsyncRequestNotUsableException.class)
    public void handleAsyncNotUsable(AsyncRequestNotUsableException ex, HttpServletRequest request) {
        log.debug("İstemci bağlantıyı kapattı: {} {}", request.getMethod(), request.getRequestURI());
    }

    /** spring.servlet.multipart limitleri aşıldı (dosya > 5MB veya istek > 80MB). */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUpload(MaxUploadSizeExceededException ex, HttpServletRequest request) {
        return respond(ErrorCode.FILE_TOO_LARGE, null, request, List.of());
    }

    // =====================================================================
    // Veritabanı çakışmaları (409)
    // =====================================================================

    /** @Version alanı: kayıt okunduktan sonra başka bir istek tarafından değiştirilmiş. */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleOptimisticLock(ObjectOptimisticLockingFailureException ex, HttpServletRequest request) {
        return respond(ErrorCode.CONCURRENT_MODIFICATION, null, request, List.of());
    }

    /**
     * Servis katmanındaki kontrollerden kaçan kısıt ihlalleri (örn. iki eşzamanlı başvuru).
     * SQL ayrıntısı istemciye gönderilmez.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        log.warn("Veri bütünlüğü ihlali: {} {} -> {}", request.getMethod(), request.getRequestURI(),
                ex.getMostSpecificCause().getMessage());
        return respond(ErrorCode.DATA_CONFLICT, null, request, List.of());
    }

    // =====================================================================
    // Güvenlik (401 / 403)
    // =====================================================================

    /**
     * {@code @PreAuthorize} reddi (örn. aday İK ucunu çağırdı). Bu hata controller içinde
     * oluştuğu için güvenlik filtresine ulaşmaz; burada yakalanmazsa aşağıdaki genel handler 500 döndürürdü.
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return respond(ErrorCode.ACCESS_DENIED, null, request, List.of());
    }

    /**
     * Girişte yanlış e-posta veya şifre. DaoAuthenticationProvider "kullanıcı yok" durumunu da
     * bu hataya çevirir; iki durum istemciye aynı görünür.
     * AuthenticationException'dan daha özel olduğu için Spring önce bu handler'ı seçer.
     */
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleBadCredentials(BadCredentialsException ex, HttpServletRequest request) {
        return respond(ErrorCode.INVALID_CREDENTIALS, null, request, List.of());
    }

    /** Controller veya servis içinde oluşan diğer kimlik doğrulama hataları. */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        return respond(ErrorCode.UNAUTHORIZED, null, request, List.of());
    }

    // =====================================================================
    // Kapasite (503)
    // =====================================================================

    /** Asenkron iş kuyruğu dolu veya @ConcurrencyLimit bekleme yerine reddetti. */
    @ExceptionHandler({TaskRejectedException.class, InvocationRejectedException.class})
    public ResponseEntity<ErrorResponse> handleBusy(RuntimeException ex, HttpServletRequest request) {
        log.warn("Kapasite aşıldı: {} {} -> {}", request.getMethod(), request.getRequestURI(), ex.getClass().getSimpleName());
        return respond(ErrorCode.SERVICE_BUSY, null, request, List.of());
    }

    // =====================================================================
    // Beklenmeyen hatalar (500)
    // =====================================================================

    /** Diğer handler'ların yakalamadığı her şey. Ayrıntı yalnızca loga yazılır. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Beklenmeyen hata: {} {}", request.getMethod(), request.getRequestURI(), ex);
        return respond(ErrorCode.INTERNAL_ERROR, null, request, List.of());
    }

    // =====================================================================
    // Yardımcı metotlar
    // =====================================================================

    private ResponseEntity<ErrorResponse> respond(ErrorCode code, String message, HttpServletRequest request,
                                                  List<ErrorResponse.FieldError> fieldErrors) {
        // İçerik türü açıkça JSON verilir: istemcinin Accept başlığı JSON içermese bile (örn. EventSource
        // "text/event-stream", PDF indirme "application/pdf" ister) hata yanıtı yazılabilsin. Aksi halde
        // içerik pazarlığı başarısız olur ve asıl hata (örn. 401) yerine işlenmemiş bir istisna oluşur.
        return ResponseEntity.status(code.getStatus())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body(code, message, request, fieldErrors));
    }

    /** ErrorResponse nesnesini oluşturur; mesaj verilmemişse kodun varsayılan mesajı kullanılır. */
    private ErrorResponse body(ErrorCode code, String message, HttpServletRequest request,
                               List<ErrorResponse.FieldError> fieldErrors) {
        return ErrorResponse.of(code, message, request.getRequestURI(), fieldErrors);
    }
}
