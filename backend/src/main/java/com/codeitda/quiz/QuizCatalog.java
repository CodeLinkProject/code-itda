package com.codeitda.quiz;

import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class QuizCatalog {
    private final QuizQuestionRepository questions;

    QuizCatalog(QuizQuestionRepository questions) {
        this.questions = questions;
    }

    public List<Long> questionIds(String subjectCode) {
        return questions.findIdsBySubject(subjectCode);
    }

    public QuizQuestion reference(long questionId) {
        return questions.getReferenceById(questionId);
    }
}
