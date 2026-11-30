package dev.salvatore.ledger.config;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.salvatore.ledger.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** The generated OpenAPI document is part of the product: these tests pin what it must contain. No token is sent. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OpenApiDocsTest {

    private static final String[][] OPERATIONS = {
            {"/api/v1/auth/register", "post"},
            {"/api/v1/auth/login", "post"},
            {"/api/v1/accounts", "post"},
            {"/api/v1/accounts/{accountId}", "get"},
            {"/api/v1/orders", "post"},
            {"/api/v1/orders/{orderId}", "get"},
            {"/api/v1/orders/{orderId}/pay", "post"},
            {"/api/v1/orders/{orderId}/confirm", "post"},
            {"/api/v1/orders/{orderId}/consolidate", "post"},
            {"/api/v1/orders/{orderId}/cancel", "post"},
            {"/api/v1/payments", "post"},
            {"/api/v1/transactions/{transactionId}/reversal", "post"},
    };

    @Autowired
    private MockMvc mockMvc;

    private ResultActions docs() throws Exception {
        return mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }

    @Test
    void theDocumentIsPublicAndDescribesTheApi() throws Exception {
        docs().andExpect(jsonPath("$.openapi", startsWith("3.")))
                .andExpect(jsonPath("$.info.title").value("ledger-api"))
                .andExpect(jsonPath("$.info.version").value("v1"));
    }

    @Test
    void everyEndpointIsDocumented() throws Exception {
        ResultActions result = docs();
        for (String[] operation : OPERATIONS) {
            result.andExpect(jsonPath("$.paths['" + operation[0] + "']." + operation[1]).exists());
        }
    }

    @Test
    void theBearerSchemeIsDeclaredAndRequiredByDefault() throws Exception {
        docs().andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat").value("JWT"))
                .andExpect(jsonPath("$.security[0].bearerAuth").isArray());
    }

    @Test
    void theAuthEndpointsOptOutOfTheBearerRequirement() throws Exception {
        docs().andExpect(jsonPath("$.paths['/api/v1/auth/login'].post.security").isArray())
                .andExpect(jsonPath("$.paths['/api/v1/auth/login'].post.security").isEmpty())
                .andExpect(jsonPath("$.paths['/api/v1/auth/register'].post.security").isEmpty());
    }

    @Test
    void errorsAreDocumentedAsProblemDetails() throws Exception {
        docs().andExpect(jsonPath(
                        "$.paths['/api/v1/accounts/{accountId}'].get.responses['404'].content['application/problem+json']")
                        .exists())
                .andExpect(jsonPath(
                        "$.paths['/api/v1/payments'].post.responses['422'].content['application/problem+json']")
                        .exists())
                .andExpect(jsonPath("$.paths['/api/v1/payments'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/payments'].post.responses['200']").exists());
    }

    @Test
    void requestSchemasDocumentAmountsAndHideValidationHelpers() throws Exception {
        docs().andExpect(jsonPath("$.components.schemas.PaymentRequest.properties.amountMinor.description").exists())
                .andExpect(jsonPath("$.components.schemas.PaymentRequest.properties.distinctAccounts").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.CreateOrderRequest.properties.distinctAccounts")
                        .doesNotExist());
    }

    @Test
    void swaggerUiIsReachableWithoutAToken() throws Exception {
        mockMvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
    }
}