package io.marketplace.services.chat.client.ai.response.component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.marketplace.services.chat.common.constant.AiContract;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import lombok.Builder;

import org.jspecify.annotations.Nullable;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
@Builder
public record AiResponseBankResolution(
        @Nullable @Pattern(regexp = AiContract.NAPAS_BANK_CODE_PATTERN) @JsonProperty("bankCode")
                String bankCode,
        @NotBlank String status,
        @JsonProperty("account_no") @Nullable String accountNo,
        @JsonProperty("directory_version") @Nullable Integer directoryVersion,
        @Nullable @Valid List<AiResponseBankEvidence> evidence) {}
