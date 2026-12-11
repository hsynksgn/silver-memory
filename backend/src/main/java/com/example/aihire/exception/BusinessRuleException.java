package com.example.aihire.exception;

/**
 * İstek geçerli ama bir iş kuralını ihlal ediyor (422).
 * Örnekler: profil CV'si yokken ilan önerisi istemek, kapalı ilana başvurmak,
 * mülakat oturum limitinin dolması.
 */
public class BusinessRuleException extends ApiException {

    public BusinessRuleException(String message) {
        super(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }
}
