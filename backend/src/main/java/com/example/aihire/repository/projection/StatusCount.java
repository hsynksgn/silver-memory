package com.example.aihire.repository.projection;

import com.example.aihire.enums.ApplicationStatus;

/**
 * İlan istatistikleri için durum bazında başvuru sayısı.
 */
public interface StatusCount {

    ApplicationStatus getStatus();

    Long getCount();
}
