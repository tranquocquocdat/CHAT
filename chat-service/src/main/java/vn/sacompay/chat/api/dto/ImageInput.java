package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ImageInput(
        @JsonProperty("media_type") String mediaType,
        @JsonProperty("data_base64") String dataBase64) {}
