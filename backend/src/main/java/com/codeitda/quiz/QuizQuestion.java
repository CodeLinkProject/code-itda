package com.codeitda.quiz;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import java.util.List;

@Entity
public class QuizQuestion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String subjectCode;

    @Column(nullable = false)
    private String conceptCode;

    @Column(nullable = false)
    private String prompt;

    @Column(nullable = false)
    private int correctOptionNumber;

    @Column(nullable = false)
    private String explanation;

    @OneToMany(mappedBy = "question")
    @OrderBy("optionNumber")
    private List<QuizOption> options;

    protected QuizQuestion() {
    }

    public Long getId() { return id; }
    public String getConceptCode() { return conceptCode; }
    public String getPrompt() { return prompt; }
    public int getCorrectOptionNumber() { return correctOptionNumber; }
    public String getExplanation() { return explanation; }
    public List<QuizOption> getOptions() { return List.copyOf(options); }
}
