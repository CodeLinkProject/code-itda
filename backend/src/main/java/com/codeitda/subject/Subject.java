package com.codeitda.subject;

import jakarta.persistence.*;

@Entity @Table(name = "subjects")
public class Subject {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "subject_code", nullable = false, unique = true, length = 20) private String code;
    @Column(nullable = false, length = 100) private String name;
    @Column(name = "display_order", nullable = false) private int displayOrder;
    protected Subject() {}
    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
}
