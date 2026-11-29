package vn.sacompay.chat.api.mapper;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.sacompay.chat.generated.model.*;
import vn.sacompay.chat.support.Json;

/** Typed boundary conversion; internal stored snapshots do not depend on generated classes. */
@Component
@RequiredArgsConstructor
public class ApiResponseMapper {
    private final Json json;

    public OpenChatResponse open(vn.sacompay.chat.api.dto.OpenChatResponse value) {
        return json.mapper.convertValue(value, OpenChatResponse.class);
    }

    public SendResponse send(vn.sacompay.chat.api.dto.SendResponse value) {
        return json.mapper.convertValue(value, SendResponse.class);
    }

    public HistoryPage history(vn.sacompay.chat.api.dto.HistoryPage value) {
        return json.mapper.convertValue(value, HistoryPage.class);
    }

    public DemoCatalog catalog(vn.sacompay.chat.demo.DemoCatalog value) {
        return json.mapper.convertValue(value, DemoCatalog.class);
    }
}
