package com.codeitda.learning;

import com.codeitda.learning.LearningDtos.Answer;
import com.codeitda.learning.LearningDtos.AnswerRequest;
import com.codeitda.auth.AuthenticatedMember;
import com.codeitda.learning.LearningDtos.Data;
import com.codeitda.learning.LearningDtos.Overview;
import com.codeitda.learning.LearningDtos.Reviews;
import com.codeitda.learning.LearningDtos.Session;
import com.codeitda.learning.LearningDtos.StartRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(LearningController.BASE_PATH)
public class LearningController {
    public static final String BASE_PATH = "/api/v1/learning";

    private final LearningService learning;

    LearningController(LearningService learning) {
        this.learning = learning;
    }

    @GetMapping("/overview")
    Data<Overview> overview(@AuthenticationPrincipal Jwt jwt) {
        return new Data<>(learning.overview(AuthenticatedMember.id(jwt)));
    }

    @GetMapping("/reviews")
    Data<Reviews> reviews(@AuthenticationPrincipal Jwt jwt) {
        return new Data<>(learning.reviewOverview(AuthenticatedMember.id(jwt)));
    }

    @PostMapping("/sessions")
    Data<Session> start(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody StartRequest request) {
        return new Data<>(learning.start(AuthenticatedMember.id(jwt), request.count(), request.mode()));
    }

    @GetMapping("/sessions/{id}")
    Data<Session> get(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return new Data<>(learning.get(AuthenticatedMember.id(jwt), id));
    }

    @PostMapping("/sessions/{id}/items/{position}/answer")
    Data<Answer> answer(
        @AuthenticationPrincipal Jwt jwt, @PathVariable long id, @PathVariable int position, @Valid @RequestBody AnswerRequest request
    ) {
        return new Data<>(learning.submit(AuthenticatedMember.id(jwt), id, position, request.optionNumber()));
    }

    @GetMapping("/sessions/{id}/items/{position}/explanation")
    Data<Answer> explanation(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @PathVariable int position) {
        return new Data<>(learning.explanation(AuthenticatedMember.id(jwt), id, position));
    }

    @PostMapping("/sessions/{id}/end")
    Data<Session> end(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return new Data<>(learning.end(AuthenticatedMember.id(jwt), id));
    }

}
