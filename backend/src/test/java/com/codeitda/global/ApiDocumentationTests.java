package com.codeitda.global;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:api-docs;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop","auth.session-cleanup.enabled=false",
    "JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="})
@AutoConfigureMockMvc
class ApiDocumentationTests {
    @Autowired MockMvc mvc;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;
    private final JsonMapper mapper=new JsonMapper();

    @Test void publishedContractPreservesReviewedPathsSchemasAndSecurity() throws Exception {
        var response=mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn();
        var published=mapper.readTree(response.getResponse().getContentAsByteArray());
        try(var input=new ClassPathResource("api-docs/openapi.json").getInputStream()) {
            var reviewed=mapper.readTree(input);
            for(String field:List.of("openapi","info","paths","components","security"))
                assertEquals(normalizeRequired(reviewed.get(field)),normalizeRequired(published.get(field)),field);
        }
    }
    private tools.jackson.databind.JsonNode normalizeRequired(tools.jackson.databind.JsonNode node) {
        if(node.isObject()) {
            var result=mapper.createObjectNode();
            for(String name:node.propertyNames()) {
                var value=node.get(name);
                if(name.equals("required") && value.isArray()) {
                    var required=new ArrayList<String>();
                    value.forEach(item->required.add(item.asText()));
                    Collections.sort(required);
                    var ordered=mapper.createArrayNode(); required.forEach(ordered::add);
                    result.set(name,ordered);
                } else result.set(name,normalizeRequired(value));
            }
            return result;
        }
        if(node.isArray()) {
            var result=mapper.createArrayNode(); node.forEach(value->result.add(normalizeRequired(value))); return result;
        }
        return node;
    }
    @Test void reviewedOperationsExactlyMatchApplicationControllers() throws Exception {
        Set<String> actual=new TreeSet<>();
        mappings.getHandlerMethods().forEach((mapping,handler)->{
            if(handler.getBeanType().getName().startsWith("com.codeitda."))
                for(String path:mapping.getPatternValues())
                    if(path.startsWith("/api/v1/"))
                        mapping.getMethodsCondition().getMethods().forEach(method->actual.add(method.name()+" "+path));
        });
        Set<String> documented=new TreeSet<>();
        try(var input=new ClassPathResource("api-docs/openapi.json").getInputStream()) {
            var paths=mapper.readTree(input).get("paths");
            for(String path:paths.propertyNames()) for(String method:paths.get(path).propertyNames())
                if(Set.of("get","post","put","patch","delete").contains(method))
                    documented.add(method.toUpperCase(Locale.ROOT)+" /api/v1"+path);
        }
        assertEquals(34,documented.size());
        assertEquals(actual,documented);
    }
    @Test void swaggerUsesLocalAssetsWithoutPersistentAuthorizationOrExternalValidator() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/swagger-ui/swagger-ui-bundle.js")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs/swagger-config")).andExpect(status().isOk())
            .andExpect(jsonPath("$.persistAuthorization").value(false))
            .andExpect(jsonPath("$.validatorUrl").value(""));
    }
    @Test void documentationDoesNotMakeMemberDataPublic() throws Exception {
        mvc.perform(get("/api/v1/members/me")).andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }
}
