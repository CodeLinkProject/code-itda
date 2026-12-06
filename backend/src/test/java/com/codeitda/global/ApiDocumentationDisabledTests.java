package com.codeitda.global;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:api-docs-disabled;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop","auth.session-cleanup.enabled=false","codeitda.api-docs.enabled=false",
    "JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="})
@AutoConfigureMockMvc
class ApiDocumentationDisabledTests {
    @Autowired MockMvc mvc;
    @Test void disabledDocumentationIsNotPublic() throws Exception {
        for(String path:new String[]{"/v3/api-docs","/v3/api-docs/swagger-config","/swagger-ui/index.html","/swagger-ui/swagger-ui-bundle.js"})
            mvc.perform(get(path)).andExpect(status().is4xxClientError());
    }
}
