package com.codeitda.github.repository;

import com.codeitda.github.experiment.GitHubPublicClient;
import com.codeitda.github.experiment.PublicCodeCollector;
import com.codeitda.global.ApiException;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class GitHubRepositoryDirectory {
    public record Repository(long repositoryId,String owner,String name,String fullName,String url,String description,
                             String language,boolean archived,boolean fork) {}
    public record Page(String login,int page,boolean hasNext,boolean limited,List<Repository> repositories) {}
    private final GitHubPublicClient github;
    public GitHubRepositoryDirectory(GitHubPublicClient github) { this.github=github; }
    public Page list(GitHubSelectionStore.Account account,int page) {
        if(page<1 || page>100) throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_REPOSITORY_PAGE","저장소 페이지는 1~100 범위여야 합니다.");
        Map<String,Object> user;
        try { user=github.get("/user/{id}",account.githubUserId()); }
        catch(ApiException ex) {
            if("GITHUB_REPOSITORY_NOT_FOUND".equals(ex.code)) throw new ApiException(HttpStatus.BAD_GATEWAY,"GITHUB_ACCOUNT_UNAVAILABLE","연결된 GitHub 계정을 조회할 수 없습니다. 계정 상태와 연결을 확인해주세요.");
            throw ex;
        }
        if(number(user,"id")!=account.githubUserId()) throw unavailable();
        String login=text(user,"login");
        new PublicCodeCollector.Repository(login,"validation");
        var result=github.page("/users/{login}/repos?type=owner&sort=updated&direction=desc&per_page=30&page={page}",login,page);
        var repositories=result.items().stream()
            .filter(r->Boolean.FALSE.equals(r.get("private")) && !Boolean.TRUE.equals(r.get("disabled")))
            .filter(r->number(object(r.get("owner")),"id")==account.githubUserId())
            .map(this::repository).toList();
        return new Page(login,page,page<100 && result.hasNext(),page==100 && result.hasNext(),repositories);
    }
    public Repository validate(GitHubSelectionStore.Account account,PublicCodeCollector.Repository reference,Long expectedRepositoryId) {
        var data=github.get("/repos/{owner}/{repo}",reference.owner(),reference.name());
        if(!Boolean.FALSE.equals(data.get("private")) || Boolean.TRUE.equals(data.get("disabled"))
            || number(object(data.get("owner")),"id")!=account.githubUserId()
            || expectedRepositoryId!=null && number(data,"id")!=expectedRepositoryId) throw unavailable();
        return repository(data);
    }
    private Repository repository(Map<String,Object> value) {
        String owner=text(object(value.get("owner")),"login"),name=text(value,"name");
        new PublicCodeCollector.Repository(owner,name);
        String fullName=owner+"/"+name;
        return new Repository(number(value,"id"),owner,name,fullName,"https://github.com/"+fullName,
            optionalText(value,"description"),optionalText(value,"language"),Boolean.TRUE.equals(value.get("archived")),Boolean.TRUE.equals(value.get("fork")));
    }
    private static long number(Map<String,Object> value,String name) {
        if(value.get(name) instanceof Number number && number.longValue()>0) return number.longValue();
        throw new ApiException(HttpStatus.BAD_GATEWAY,"GITHUB_INVALID_RESPONSE","GitHub 저장소 정보가 올바르지 않습니다.");
    }
    private static String text(Map<String,Object> value,String name) {
        if(value.get(name) instanceof String text) return text;
        throw new ApiException(HttpStatus.BAD_GATEWAY,"GITHUB_INVALID_RESPONSE","GitHub 저장소 정보가 올바르지 않습니다.");
    }
    private static String optionalText(Map<String,Object> value,String name) { return value.get(name) instanceof String text ? text : null; }
    @SuppressWarnings("unchecked")
    private static Map<String,Object> object(Object value) {
        if(value instanceof Map<?,?> map) return (Map<String,Object>)map;
        throw new ApiException(HttpStatus.BAD_GATEWAY,"GITHUB_INVALID_RESPONSE","GitHub 저장소 정보가 올바르지 않습니다.");
    }
    private static ApiException unavailable() { return new ApiException(HttpStatus.CONFLICT,"GITHUB_SELECTION_UNAVAILABLE","연결 계정이 소유한 공개 저장소인지 확인하고 목록에서 다시 선택해주세요."); }
}
