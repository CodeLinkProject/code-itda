package com.codeitda.learning;

import com.codeitda.learning.LearningDtos.Failure;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@Order(0)
@RestControllerAdvice(assignableTypes = LearningController.class)
class LearningErrorHandler {
    private static final Logger log = LoggerFactory.getLogger(LearningErrorHandler.class);

    @ExceptionHandler(LearningException.class)
    ResponseEntity<Failure> learningFailure(LearningException error) {
        return ResponseEntity.status(error.status()).body(new Failure(error.code(), error.getMessage()));
    }

    @ExceptionHandler({
        MethodArgumentNotValidException.class,
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class
    })
    ResponseEntity<Failure> invalidRequest() {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(new Failure("INVALID_REQUEST", "요청 값이나 형식을 확인해 주세요."));
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<Failure> storageUnavailable(DataAccessException error) {
        log.error("Learning data access failed", error);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
            .body(new Failure("STORAGE_UNAVAILABLE", "학습 기록을 처리하지 못했어요. 잠시 후 다시 시도해 주세요."));
    }
}
