package vn.sacompay.chat.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Image data for messages containing images.
 */
public record ImageData(
    @NotBlank(message = "media_type is required")
    @Pattern(regexp = "image/png|image/jpeg", message = "media_type must be image/png or image/jpeg")
    String mediaType,
    
    @NotBlank(message = "data_base64 is required")
    String dataBase64
) {}
