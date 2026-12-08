package com.codeitda.learning;

import org.springframework.http.HttpStatus;

final class LearningException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    LearningException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    HttpStatus status() { return status; }
    String code() { return code; }

    static LearningException sessionNotFound() {
        return new LearningException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "학습 세션을 찾을 수 없어요.");
    }

    static LearningException itemNotFound() {
        return new LearningException(HttpStatus.NOT_FOUND, "ITEM_NOT_FOUND", "문항 또는 제출한 해설을 찾을 수 없어요.");
    }
}
