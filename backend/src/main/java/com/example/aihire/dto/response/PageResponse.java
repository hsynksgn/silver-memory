package com.example.aihire.dto.response;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * Sayfalı liste yanıtı.
 * <p>
 * Spring'in Page nesnesi doğrudan JSON'a çevrildiğinde iç yapısı sürümden sürüme değişebilir;
 * bu sınıf istemciye sabit ve sade bir biçim sunar.
 *
 * @param content       bu sayfadaki öğeler
 * @param page          sayfa numarası (0'dan başlar)
 * @param size          sayfa boyutu
 * @param totalElements toplam öğe sayısı
 * @param totalPages    toplam sayfa sayısı
 * @param last          son sayfa mı
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last
) {

    /** Zaten DTO içeren bir Page'den yanıt üretir. */
    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages(), page.isLast());
    }

    /** Entity içeren bir Page'i verilen dönüştürücüyle DTO'ya çevirerek yanıt üretir. */
    public static <E, T> PageResponse<T> from(Page<E> page, Function<E, T> mapper) {
        return from(page.map(mapper));
    }
}
