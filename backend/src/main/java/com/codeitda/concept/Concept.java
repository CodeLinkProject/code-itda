package com.codeitda.concept;

import com.codeitda.subject.SubjectUnit;
import jakarta.persistence.*;

@Entity @Table(name = "concepts")
public class Concept {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "unit_id", nullable = false) private SubjectUnit unit;
    @Column(name = "concept_code", nullable = false, unique = true, length = 20) private String code;
    @Column(nullable = false, length = 100) private String title;
    @Column(nullable = false, length = 500) private String summary;
    @Column(nullable = false, columnDefinition = "TEXT") private String content;
    @Column(nullable = false, columnDefinition = "TEXT") private String example;
    @Column(name = "dialect_note", nullable = false, columnDefinition = "TEXT") private String dialectNote;
    @Column(name = "display_order", nullable = false) private int displayOrder;
    protected Concept() {}
    public Long getId() { return id; }
    public SubjectUnit getUnit() { return unit; }
    public String getCode() { return code; }
    public String getTitle() { return title; }
    public String getSummary() { return summary; }
    public String getContent() { return content; }
    public String getExample() { return example; }
    public String getDialectNote() { return dialectNote; }
}
