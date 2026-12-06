package com.codeitda.github.repository;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name="github_repository_selections",uniqueConstraints=@UniqueConstraint(
    name="uk_github_selection_repository",columnNames={"identity_id","github_repository_id"}))
public class GitHubRepositorySelection {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="identity_id",nullable=false) private Long identityId;
    @Column(name="github_repository_id",nullable=false) private Long repositoryId;
    @Column(nullable=false,length=100) private String owner;
    @Column(nullable=false,length=100) private String name;
    @Column(name="selected_at",nullable=false,updatable=false) private Instant selectedAt;
    protected GitHubRepositorySelection() {}
    GitHubRepositorySelection(long identityId,GitHubRepositoryDirectory.Repository repository) {
        this.identityId=identityId;this.repositoryId=repository.repositoryId();
        updateName(repository.owner(),repository.name());this.selectedAt=Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
    void updateName(String owner,String name) { this.owner=owner;this.name=name; }
    public Long getRepositoryId() { return repositoryId; }
    public String getOwner() { return owner; }
    public String getName() { return name; }
    public Instant getSelectedAt() { return selectedAt; }
}
