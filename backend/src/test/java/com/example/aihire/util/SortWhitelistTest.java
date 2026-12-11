package com.example.aihire.util;

import com.example.aihire.exception.BadRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Sıralama izin listesi: izinli alanlar geçer, diğerleri 400; sıralama yoksa varsayılan eklenir.
 */
class SortWhitelistTest {

    @Test
    @DisplayName("Sıralama verilmezse varsayılan sıralama eklenir; sayfa bilgisi korunur")
    void defaultSort() {
        Pageable result = SortWhitelist.apply(PageRequest.of(2, 15), SortWhitelist.JOB_FIELDS, SortWhitelist.JOB_DEFAULT);

        assertThat(result.getPageNumber()).isEqualTo(2);
        assertThat(result.getPageSize()).isEqualTo(15);
        assertThat(result.getSort()).isEqualTo(SortWhitelist.JOB_DEFAULT);
    }

    @Test
    @DisplayName("İzinli alanlar (çoklu, yönlü) sırasıyla geçer; boşlar sona, en sona id eklenir")
    void allowedSort() {
        Pageable requested = PageRequest.of(3, 10, Sort.by(Sort.Order.asc("title"), Sort.Order.desc("createdAt")));

        Pageable result = SortWhitelist.apply(requested, SortWhitelist.JOB_FIELDS, SortWhitelist.JOB_DEFAULT);

        assertThat(result.getPageNumber()).isEqualTo(3);
        assertThat(result.getPageSize()).isEqualTo(10);
        assertThat(result.getSort()).isEqualTo(Sort.by(Sort.Order.asc("title").nullsLast(),
                Sort.Order.desc("createdAt").nullsLast(), Sort.Order.asc("id")));
        // İstemci id'yi kendisi verdiyse ikinci kez eklenmez
        Pageable byId = PageRequest.of(0, 10, Sort.by(Sort.Order.desc("id")));
        assertThat(SortWhitelist.apply(byId, SortWhitelist.JOB_FIELDS, SortWhitelist.JOB_DEFAULT).getSort())
                .isEqualTo(Sort.by(Sort.Order.desc("id").nullsLast()));
        assertThat(SortWhitelist.apply(Pageable.unpaged(), SortWhitelist.JOB_FIELDS, SortWhitelist.JOB_DEFAULT).isUnpaged()).isTrue();
    }

    @Test
    @DisplayName("İzin listesinde olmayan alan (iç içe yol dahil) Türkçe mesajla reddedilir")
    void rejectedSort() {
        assertThatThrownBy(() -> SortWhitelist.apply(PageRequest.of(0, 10, Sort.by("title", "recruiter.password")),
                SortWhitelist.JOB_FIELDS, SortWhitelist.JOB_DEFAULT))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("recruiter.password")
                .hasMessageContaining("İzin verilen alanlar");
        assertThatThrownBy(() -> SortWhitelist.apply(PageRequest.of(0, 10, Sort.by("embedding")),
                SortWhitelist.APPLICATION_FIELDS, SortWhitelist.APPLICATION_DEFAULT))
                .isInstanceOf(BadRequestException.class);
    }
}
