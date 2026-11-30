package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ImageInput(
        @JsonProperty("mediaType") String mediaType,
        @JsonProperty("dataBase64") String dataBase64) {}
