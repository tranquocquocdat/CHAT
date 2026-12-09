package io.marketplace.services.chat.client.ai;

import static org.assertj.core.api.Assertions.assertThat;

import io.marketplace.services.chat.client.ai.request.UnderstandRequest;
import io.marketplace.services.chat.client.ai.request.component.AiRequestImage;
import io.marketplace.services.chat.client.ai.request.component.AiRequestMessage;
import io.marketplace.services.chat.client.ai.response.UnderstandResponse;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class AiPayloadValidationTest {
    @Test
    void optionalQrFieldsMayBeNullButCandidateValueEvidenceAndSourceAreRequired() {
        ObjectMapper mapper = new ObjectMapper();
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            JsonNode node =
                    mapper.readTree(
                            """
                {"schema_version":1,"request_id":"r","intent":"transfer.domestic","relation":"new",
                 "change_type":"fill","language":"vi","meta":{"prompt_version":"understand.v3"},
                 "image":{"status":"OK","description":null,"qr_transfer":{"bank_bin":null,"account_no":null,"amount":null,"reference":null}},
                 "fields":{"amount":[{"value":500000,"evidence":"500k","from":"text"}]}}
                """);
            assertThat(validator.validate(mapper.treeToValue(node, UnderstandResponse.class)))
                    .isEmpty();
            for (String field : java.util.List.of("value", "evidence", "from")) {
                JsonNode invalid = node.deepCopy();
                ((tools.jackson.databind.node.ObjectNode)
                                invalid.path("fields").path("amount").get(0))
                        .remove(field);
                assertThat(
                                validator.validate(
                                        mapper.treeToValue(invalid, UnderstandResponse.class)))
                        .as(field)
                        .isNotEmpty();
            }
            ((tools.jackson.databind.node.ObjectNode) node.path("fields").path("amount").get(0))
                    .put("value", 0);
            assertThat(validator.validate(mapper.treeToValue(node, UnderstandResponse.class)))
                    .isNotEmpty();
        }
    }

    @Test
    void minimalResponseAllowsAbsentOptionalSectionsButRequiresEnvelopeAndMeta() {
        ObjectMapper mapper = new ObjectMapper();
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            JsonNode node =
                    mapper.readTree(
                            """
                {"schema_version":1,"request_id":"r","intent":"unknown","relation":"other",
                 "change_type":"none","language":"vi","meta":{"prompt_version":"understand.v3"}}
                """);
            assertThat(validator.validate(mapper.treeToValue(node, UnderstandResponse.class)))
                    .isEmpty();
            for (String required :
                    java.util.List.of(
                            "schema_version",
                            "request_id",
                            "intent",
                            "relation",
                            "change_type",
                            "language",
                            "meta")) {
                JsonNode invalid = node.deepCopy();
                ((tools.jackson.databind.node.ObjectNode) invalid).remove(required);
                assertThat(
                                validator.validate(
                                        mapper.treeToValue(invalid, UnderstandResponse.class)))
                        .as(required)
                        .isNotEmpty();
            }
            ((tools.jackson.databind.node.ObjectNode) node.path("meta")).remove("prompt_version");
            assertThat(validator.validate(mapper.treeToValue(node, UnderstandResponse.class)))
                    .isNotEmpty();
        }
    }

    @Test
    void requestNeedsTextOrImageAndNestedImageData() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            UnderstandRequest valid =
                    new UnderstandRequest(
                            1,
                            "r",
                            "t",
                            null,
                            java.util.List.of("unknown"),
                            new AiRequestMessage("hello", null),
                            null,
                            null);
            assertThat(validator.validate(valid)).isEmpty();
            UnderstandRequest invalid =
                    new UnderstandRequest(
                            1,
                            "r",
                            "t",
                            "vi",
                            java.util.List.of("unknown"),
                            new AiRequestMessage(" ", null),
                            null,
                            null);
            assertThat(validator.validate(invalid)).isNotEmpty();
            AiRequestImage image = new AiRequestImage("i", "image/png", null);
            invalid =
                    new UnderstandRequest(
                            1,
                            "r",
                            "t",
                            "vi",
                            java.util.List.of("unknown"),
                            new AiRequestMessage("", image),
                            null,
                            null);
            assertThat(validator.validate(invalid)).isNotEmpty();
        }
    }
}
