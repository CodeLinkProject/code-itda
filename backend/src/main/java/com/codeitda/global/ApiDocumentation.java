package com.codeitda.global;

import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.OpenAPI;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

/** Keep the reviewed contract, including error bodies and cookie requirements, as the single source. */
@Configuration
public class ApiDocumentation {
    @Bean
    OpenApiCustomizer reviewedApiContract() throws java.io.IOException {
        OpenAPI contract;
        try (var input = new ClassPathResource("api-docs/openapi.json").getInputStream()) {
            contract = Json.mapper().readValue(input, OpenAPI.class);
        }
        return generated -> {
            generated.setOpenapi(contract.getOpenapi());
            generated.setInfo(contract.getInfo());
            generated.setServers(contract.getServers());
            generated.setTags(contract.getTags());
            generated.setPaths(contract.getPaths());
            generated.setComponents(contract.getComponents());
            generated.setSecurity(contract.getSecurity());
        };
    }
}
