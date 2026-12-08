package com.codeitda.github.repository;

import com.codeitda.global.ApiException;
import org.springframework.http.HttpStatus;

public record RepositoryReference(String owner,String name) {
    public RepositoryReference {
        if(owner==null || name==null || !owner.matches("[A-Za-z0-9][A-Za-z0-9-]{0,38}")
            || !name.matches("[A-Za-z0-9_.-]{1,100}") || name.equals(".") || name.equals("..")) {
            throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_REPOSITORY","GitHub의 owner/repository 형식으로 입력해주세요.");
        }
    }
    public String fullName() { return owner+"/"+name; }
}
