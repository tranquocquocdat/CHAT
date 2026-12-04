package io.marketplace.services.chat.client.ai;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.client.ai.mapper.AiResponseMapper;
import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.client.ai.response.component.*;
import io.marketplace.services.chat.common.constant.*;
import io.marketplace.services.chat.model.api.*;

import org.junit.jupiter.api.Test;

import java.util.List;

class AiResponseMappingTest {
    @Test
    void controlMapsProtocolSignalsWithoutChangingTheRawDto() {
        var raw =
                UnderstandResponse.builder()
                        .intent("transfer.domestic")
                        .relation("continue")
                        .change_type("cancel")
                        .image(AiResponseImage.builder().status("OK").build())
                        .build();
        var control = AiResponseMapper.control(raw);
        assertThat(control.intent()).isEqualTo("transfer.domestic");
        assertThat(control.relation()).isEqualTo(AiRelation.CONTINUE);
        assertThat(control.changeType()).isEqualTo(AiChangeType.CANCEL);
        assertThat(control.imageStatus()).isEqualTo(AiImageStatus.OK);
        assertThat(control.promptAttack()).isFalse();
        assertThat(raw.change_type()).isEqualTo("cancel");
    }

    @Test
    void qrRequiresANewImageAndSuccessfulDecodedStatus() {
        var qr = AiResponseQrTransfer.builder().accountNo("0012345678").build();
        var raw =
                UnderstandResponse.builder()
                        .image(
                                AiResponseImage.builder()
                                        .status("OK")
                                        .qrStatus("qr_decoded")
                                        .qrTransfer(qr)
                                        .build())
                        .build();
        var input =
                new MessageRequest("id", MessageRequest.TypeEnum.IMAGE)
                        .image(new ImageInput(ImageInput.MediaTypeEnum.IMAGE_PNG, "image"));
        assertThat(AiResponseMapper.qr(raw, input)).isSameAs(qr);
        assertThat(AiResponseMapper.qr(raw, null)).isNull();
        for (String status : List.of("TIMEOUT", "ERROR", "NOT_A_DOCUMENT")) {
            var failed =
                    UnderstandResponse.builder()
                            .image(
                                    AiResponseImage.builder()
                                            .status(status)
                                            .qrStatus("qr_decoded")
                                            .qrTransfer(qr)
                                            .build())
                            .build();
            assertThat(AiResponseMapper.qr(failed, input)).isNull();
        }
    }
}
