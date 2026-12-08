package com.codeitda.quiz;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

@Entity
public class QuizOption {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private QuizQuestion question;

    @Column(nullable = false)
    private int optionNumber;

    @Column(nullable = false)
    private String optionText;

    protected QuizOption() {
    }

    public int getOptionNumber() { return optionNumber; }
    public String getOptionText() { return optionText; }
}
