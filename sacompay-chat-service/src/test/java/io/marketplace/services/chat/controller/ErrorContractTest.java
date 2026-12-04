package io.marketplace.services.chat.controller;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.TestServices;
import io.marketplace.services.chat.common.constant.ErrorCode;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.exception.BadRequestException;
import io.marketplace.services.chat.common.exception.ConflictException;
import io.marketplace.services.chat.common.exception.ForbiddenException;
import io.marketplace.services.chat.common.exception.NotFoundException;
import io.marketplace.services.chat.common.exception.ServiceUnavailableException;
import io.marketplace.services.chat.common.exception.UnauthorizedException;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import tools.jackson.databind.ObjectMapper;

import java.util.List;

class ErrorContractTest {
    @Test
    void mobileErrorConstantsAreNumericServiceCodes() {
        assertThat(ErrorCode.INVALID_REQUEST).isEqualTo("013.S01.400.07");
        assertThat(ErrorCode.STALE_DRAFT).isEqualTo("013.S01.409.03");
    }

    private final ApiErrors handler = new ApiErrors(TestServices.messages());
    private final ObjectMapper mapper = new ObjectMapper();

    @RestController
    static class LockedAccountController {
        @GetMapping("/test/admin-lock")
        void locked() {
            throw new ForbiddenException("013.S01.403.01", "", true);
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
                                        "{\"errors\":[{\"code\":\"013.S01.403.01\",\"message\":\"\",\"showMessage\":true}]}"));
    }

    @Test
    void forbiddenUsesTheCallersCodeMessageAndDisplayFlag() {
        var response = handler.error(new ForbiddenException("013.S01.403.01", "", true));
        assertThat(response.getStatusCode().value()).isEqualTo(403);
        assertThat(mapper.writeValueAsString(response.getBody()))
                .isEqualTo(
                        "{\"errors\":[{\"code\":\"013.S01.403.01\",\"message\":\"\",\"showMessage\":true}]}");
    }

    @Test
    void exceptionTypesSelectStatusAndKeepExplicitDisplayPolicy() {
        for (var exception :
                List.of(
                        new BadRequestException(ErrorCode.INVALID_REQUEST, "Invalid input", false),
                        new UnauthorizedException(
                                ErrorCode.AUTHENTICATION_REQUIRED, "Login required", true),
                        new NotFoundException(ErrorCode.CHAT_NOT_FOUND, "Not found", true),
                        new ConflictException(ErrorCode.STALE_DRAFT, "Changed", true),
                        new ServiceUnavailableException(
                                ErrorCode.SAMI_UNAVAILABLE, "Try later", false))) {
            var response = handler.error(exception);
            assertThat(response.getStatusCode().value()).isEqualTo(exception.getStatus());
            assertThat(response.getBody().getErrors().getFirst().getShowMessage())
                    .isEqualTo(exception.isShowMessage());
        }
    }

    @Test
    void businessErrorUsesTheStandardErrorsArray() {
        var response =
                handler.error(new ApiException(409, "013.S01.409.03", "Draft changed.", false));
        var json = mapper.valueToTree(response.getBody());
        assertThat(json.path("errors").get(0).path("code").asText()).isEqualTo("013.S01.409.03");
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
