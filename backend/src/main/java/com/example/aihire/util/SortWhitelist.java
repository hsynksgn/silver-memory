package com.example.aihire.util;

import com.example.aihire.exception.BadRequestException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Sayfalı listelerde istemcinin gönderdiği sıralama alanlarını izin verilen listeyle sınırlar.
 * <p>
 * Neden gerekli: Spring Data {@code sort} parametresini doğrudan entity yoluna çevirir. Kısıtlanmazsa
 * istemci gizli kolonlara (ör. {@code recruiter.password}, vektörler, CV metni) göre sıralama yapıp dolaylı
 * bilgi çıkarabilir; bilinmeyen bir alan ise {@code PropertyReferenceException} ile 500 döndürür.
 * İzin verilmeyen alan 400 ile reddedilir. Sıralama verilmemişse varsayılan sıralama uygulanır
 * (sayfalar arası tutarlı sonuç için).
 * <p>
 * İstemcinin sıralamasına iki kural eklenir:
 * <ul>
 *   <li><b>Boş değerler sona:</b> PostgreSQL azalan sıralamada NULL'ları başa koyar; "puana göre" listede analizi
 *       bitmemiş veya başarısız başvurular en uyumlu adayların önüne geçerdi. Karşılaştırma sorgusundaki
 *       {@code NULLS LAST} ile aynı davranış.</li>
 *   <li><b>id ile eşitlik bozma:</b> Eşit değerlerin (aynı puan) sırası belirsizdir; sayfalar arasında kayıt tekrar
 *       eder veya kaybolur. Son ölçüt olarak id eklenir.</li>
 * </ul>
 */
public final class SortWhitelist {

    /** Herkese açık ve İK ilan listeleri. */
    public static final Set<String> JOB_FIELDS = Set.of("id", "createdAt", "title", "companyName", "minExperienceYears", "closedAt");
    public static final Sort JOB_DEFAULT = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    /** Aday ve İK başvuru listeleri. */
    public static final Set<String> APPLICATION_FIELDS = Set.of("id", "appliedAt", "aiMatchScore", "status",
            "candidateFullName", "analyzedAt", "decidedAt");
    public static final Sort APPLICATION_DEFAULT = Sort.by(Sort.Direction.DESC, "appliedAt", "id");

    private SortWhitelist() {
    }

    /**
     * Sıralamayı doğrular; boşsa varsayılanı ekler.
     *
     * @throws BadRequestException izin verilmeyen bir alana göre sıralama istenirse
     */
    public static Pageable apply(Pageable pageable, Set<String> allowed, Sort defaultSort) {
        if (pageable.isUnpaged()) {
            return pageable;
        }
        Sort sort = pageable.getSort();
        if (sort.isUnsorted()) {
            return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), defaultSort);
        }
        List<Sort.Order> orders = new ArrayList<>();
        for (Sort.Order order : sort) {
            if (!allowed.contains(order.getProperty())) {
                throw new BadRequestException("'" + order.getProperty() + "' alanına göre sıralama yapılamaz. İzin verilen alanlar: "
                        + String.join(", ", new TreeSet<>(allowed)) + ".");
            }
            orders.add(order.nullsLast());
        }
        if (sort.getOrderFor("id") == null) {
            orders.add(Sort.Order.asc("id"));
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(orders));
    }
}
