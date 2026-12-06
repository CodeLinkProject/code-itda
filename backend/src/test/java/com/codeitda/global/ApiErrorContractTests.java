package com.codeitda.global;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.web.bind.annotation.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:api-contract;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop","auth.session-cleanup.enabled=false",
    "JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="})
@AutoConfigureMockMvc @Import(ApiErrorContractTests.Fixture.class)
class ApiErrorContractTests {
    @Autowired MockMvc mvc;
    @TestConfiguration static class Fixture { @Bean FailureController failureController() { return new FailureController(); } }
    @RestController static class FailureController {
        @GetMapping("/api/v1/test-contract/failure") void failure() { throw new IllegalStateException("sensitive-provider-content"); }
        @GetMapping("/api/v1/test-contract/parameter") String parameter(@RequestParam("required") String required) { return required; }
    }
    @Test void unknownApiHasStandard404Body() throws Exception {
        mvc.perform(get("/api/v1/no-such-resource").with(jwt())).andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND")).andExpect(jsonPath("$.timestamp").doesNotExist());
    }
    @Test void methodMismatchHasStandardBodyAndAllowHeader() throws Exception {
        mvc.perform(delete("/api/v1/subjects").with(jwt())).andExpect(status().isMethodNotAllowed())
            .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED")).andExpect(header().exists("Allow"));
    }
    @Test void unexpectedExceptionDoesNotExposeProviderContent() throws Exception {
        mvc.perform(get("/api/v1/test-contract/failure").with(jwt())).andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("sensitive-provider-content"))));
    }
    @Test void missingParameterHasStandardValidationBody() throws Exception {
        mvc.perform(get("/api/v1/test-contract/parameter").with(jwt())).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }
}
