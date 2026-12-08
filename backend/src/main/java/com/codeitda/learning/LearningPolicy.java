package com.codeitda.learning;

import java.util.List;

final class LearningPolicy {
    static final String SUBJECT_CODE = "DB";
    static final List<Integer> COUNTS = List.of(5, 10, 15, 20);
    static final int DEFAULT_COUNT = 10;
    static final int REVIEW_PERCENT = 40;

    private LearningPolicy() {
    }
}
