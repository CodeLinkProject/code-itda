package com.codeitda.subject;

import jakarta.persistence.*;

@Entity @Table(name = "subject_areas")
public class SubjectArea {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "subject_id", nullable = false) private Subject subject;
    @Column(name = "area_code", nullable = false, unique = true, length = 20) private String code;
    @Column(nullable = false, length = 100) private String name;
    @Column(name = "display_order", nullable = false) private int displayOrder;
    protected SubjectArea() {}
    public Long getId() { return id; }
    public Subject getSubject() { return subject; }
    public String getCode() { return code; }
    public String getName() { return name; }
}
