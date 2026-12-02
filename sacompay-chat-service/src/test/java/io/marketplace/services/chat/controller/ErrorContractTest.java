package io.marketplace.services.chat.controller;

import io.marketplace.services.chat.TestServices;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.exception.BadRequestException;
import io.marketplace.services.chat.common.exception.ConflictException;
import io.marketplace.services.chat.common.exception.ForbiddenException;
import io.marketplace.services.chat.common.exception.NotFoundException;
import io.marketplace.services.chat.common.exception.ServiceUnavailableException;
import io.marketplace.services.chat.common.exception.UnauthorizedException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import static org.assertj.core.api.Assertions.*;
import tools.jackson.databind.ObjectMapper;

class ErrorContractTest {
    private final ApiErrors handler = new ApiErrors(TestServices.messages());
    private final ObjectMapper mapper = new ObjectMapper();

    @RestController
    static class LockedAccountController {
        @GetMapping("/test/admin-lock")
        void locked() {
            throw new ForbiddenException("ADMIN_LOCK", "", true);
        }
    }

    @Test
    void mvcAutomaticallyMapsTheTypedException() throws Exception {
        MockMvcBuilders.standaloneSetup(new LockedAccountController())
                .setControllerAdvice(handler)
                .build()
                .perform(MockMvcRequestBuilders.get("/test/admin-lock"))
                .andExpect(MockMvcResultMatchers.status().isForbidden())
                .andExpect(
                        MockMvcResultMatchers.content()
                                .json(
                                        "{\"errors\":[{\"code\":\"ADMIN_LOCK\",\"message\":\"\",\"showMessage\":true}]}"));
    }

    @Test
    void forbiddenUsesTheCallersCodeMessageAndDisplayFlag() {
        var response = handler.error(new ForbiddenException("ADMIN_LOCK", "", true));
        assertThat(response.getStatusCode().value()).isEqualTo(403);
        assertThat(mapper.writeValueAsString(response.getBody()))
                .isEqualTo(
                        "{\"errors\":[{\"code\":\"ADMIN_LOCK\",\"message\":\"\",\"showMessage\":true}]}");
    }

    @Test
    void exceptionTypesSelectStatusAndKeepExplicitDisplayPolicy() {
        for (var exception :
                List.of(
                        new BadRequestException("BAD", "Invalid input", false),
                        new UnauthorizedException("AUTH", "Login required", true),
                        new NotFoundException("MISSING", "Not found", true),
                        new ConflictException("CONFLICT", "Changed", true),
                        new ServiceUnavailableException("DOWN", "Try later", false))) {
            var response = handler.error(exception);
            assertThat(response.getStatusCode().value()).isEqualTo(exception.getStatus());
            assertThat(response.getBody().getErrors().getFirst().getShowMessage())
                    .isEqualTo(exception.isShowMessage());
        }
    }

    @Test
    void businessErrorUsesTheStandardErrorsArray() {
        var response = handler.error(new ApiException(409, "STALE_DRAFT", "Draft changed.", false));
        var json = mapper.valueToTree(response.getBody());
        assertThat(json.path("errors").get(0).path("code").asText()).isEqualTo("STALE_DRAFT");
        assertThat(json.path("errors").get(0).path("showMessage").asBoolean()).isTrue();
        assertThat(json.has("code")).isFalse();
        assertThat(json.has("retryable")).isFalse();
    }

    @Test
    void unexpectedFailureUsesTheGenericInternalErrorWithoutLeakingDetails() {
        var response = handler.unexpected(new RuntimeException("private database detail"));
        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(mapper.writeValueAsString(response.getBody()))
                .isEqualTo(
                        "{\"errors\":[{\"code\":\"002.S00.500.00\",\"message\":\"Internal Server Error.\",\"showMessage\":false}]}");
    }

    @Test
    void frameworkErrorRetainsItsStatusAndRequiredHeaders() {
        var response =
                handler.unexpected(
                        new HttpRequestMethodNotSupportedException("PUT", List.of("POST")));
        assertThat(response.getStatusCode().value()).isEqualTo(405);
        assertThat(response.getHeaders().getAllow()).contains(HttpMethod.POST);
    }
}
