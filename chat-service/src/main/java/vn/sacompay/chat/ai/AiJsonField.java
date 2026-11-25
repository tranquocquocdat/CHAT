package vn.sacompay.chat.ai;

/** Property names in the external AI JSON envelope. */
final class AiJsonField {
    private AiJsonField() {}

    static final String SCHEMA_VERSION = "schema_version";
    static final String REQUEST_ID = "request_id";
    static final String INTENT = "intent";
    static final String RELATION = "relation";
    static final String CHANGE_TYPE = "change_type";
    static final String LANGUAGE = "language";
    static final String FIELDS = "fields";
    static final String MESSAGE = "message";
    static final String CONTENT = "content";
    static final String SAFETY = "safety";
    static final String PROMPT_ATTACK = "prompt_attack";
    static final String LOCATION = "location";
    static final String SECONDARY = "secondary";
    static final String QUERY = "query";
    static final String NEEDS = "needs";
    static final String META = "meta";
    static final String PROMPT_VERSION = "prompt_version";
    static final String OBJECTION = "objection";
    static final String FIELD = "field";
    static final String CLAIM = "claim";
    static final String EVIDENCE = "evidence";
    static final String FROM = "from";
    static final String VALUE = "value";
    static final String IMAGE = "image";
    static final String STATUS = "status";
    static final String DESCRIPTION = "description";
}
