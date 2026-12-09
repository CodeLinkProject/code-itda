package com.codeitda.mycode;

import org.springframework.http.HttpStatus;

public final class MyCodeProblem extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public MyCodeProblem(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    HttpStatus status() { return status; }
    public String code() { return code; }
}
