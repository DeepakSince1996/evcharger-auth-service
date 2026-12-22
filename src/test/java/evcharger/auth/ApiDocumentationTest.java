package evcharger.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiDocumentationTest {
    @Autowired
    MockMvc mvc;

    @Test
    void servesApiReferenceWithoutAuthentication() throws Exception {
        mvc.perform(get("/docs")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("evcharger-auth-service")));
        mvc.perform(get("/docs/data"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.reqCode=='AUTH-001')].url").value("/api/v1/auth/login"))
                .andExpect(jsonPath("$[?(@.reqCode=='AUTH-001')].requestBody[0].name").value("identifier"))
                .andExpect(jsonPath("$[?(@.reqCode=='ORG-011')].url").value("/api/v1/organizations/{orgId}/members/{memberId}/reset-password"));
    }

    @Test
    void servesAuthDataModelAndDtos() throws Exception {
        mvc.perform(get("/docs/entities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name=='user_vehicle')]").isNotEmpty());
        mvc.perform(get("/docs/dtos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name=='LoginRequest')]").isNotEmpty());
    }

    @Test
    void keepsServerLogsClosed() throws Exception {
        mvc.perform(get("/docs/logs/list")).andExpect(status().isUnauthorized());
        mvc.perform(get("/docs/model")).andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/html"));
    }
}
