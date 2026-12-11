package com.example.aihire.enums;

/**
 * Başvurunun sisteme nasıl girdiği.
 */
public enum ApplicationSource {
    /** Aday kendi hesabıyla ilana başvurdu (candidate_id dolu) */
    SELF_APPLIED,
    /** İK toplu yükleme ile CV ekledi; adayın sistemde hesabı yok (candidate_id boş) */
    RECRUITER_UPLOAD
}
