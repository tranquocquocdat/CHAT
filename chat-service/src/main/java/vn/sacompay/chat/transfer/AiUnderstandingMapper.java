package vn.sacompay.chat.transfer;

import java.util.LinkedHashMap;
import java.util.List;
import vn.sacompay.chat.ai.UnderstandModel;

/** Explicit boundary between the remote AI contract and Chat's application model. */
public final class AiUnderstandingMapper {
    private AiUnderstandingMapper() {}

    public static TransferUnderstanding toModel(UnderstandModel.Understanding source) {
        if (source == null) return null;
        var fields = new LinkedHashMap<String, List<TransferUnderstanding.Candidate>>();
        source.fields()
                .forEach(
                        (field, candidates) ->
                                fields.put(
                                        field,
                                        candidates.stream()
                                                .map(
                                                        candidate ->
                                                                new TransferUnderstanding.Candidate(
                                                                        candidate.value(),
                                                                        candidate.evidence(),
                                                                        candidate.from()))
                                                .toList()));
        var safety = source.safety();
        var image = source.image();
        var objection = source.objection();
        return new TransferUnderstanding(
                source.schema_version(),
                source.request_id(),
                source.intent(),
                source.relation(),
                source.change_type(),
                source.language(),
                fields,
                safety == null
                        ? null
                        : new TransferUnderstanding.Safety(
                                safety.prompt_attack(), safety.location()),
                image == null
                        ? null
                        : new TransferUnderstanding.Image(image.status(), image.description()),
                source.meta() == null ? null : source.meta().prompt_version(),
                objection == null
                        ? null
                        : new TransferUnderstanding.Objection(
                                objection.field(), objection.claim(), objection.evidence()));
    }
}
