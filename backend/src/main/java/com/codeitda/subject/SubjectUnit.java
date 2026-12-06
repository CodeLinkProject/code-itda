package com.codeitda.subject;

import jakarta.persistence.*;

@Entity @Table(name = "subject_units")
public class SubjectUnit {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "area_id", nullable = false) private SubjectArea area;
    @Column(name = "unit_code", nullable = false, unique = true, length = 20) private String code;
    @Column(nullable = false, length = 100) private String name;
    @Column(name = "display_order", nullable = false) private int displayOrder;
    protected SubjectUnit() {}
    public Long getId() { return id; }
    public SubjectArea getArea() { return area; }
    public String getCode() { return code; }
    public String getName() { return name; }
}
