package io.marketplace.services.chat.common.constant;

/** Internal HTTP headers and demo banking routes. */
public final class IntegrationContract {
    private IntegrationContract() {}

    public static final String INTERNAL_KEY_HEADER = "X-Internal-Key";
    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String BANKING_PREFIX = "/mock/banking/v1";
    public static final String BANKS_PATH = "/banks";
    public static final String BENEFICIARIES_QUERY = "/beneficiaries?customer_id=";
    public static final String ACCOUNTS_QUERY = "/accounts?customer_id=";
    public static final String NAME_INQUIRY_PATH = "/name-inquiry";
    public static final String TOPUP_SETTINGS_PATH =
            "/setting/data-items?groupCode=FEATURE_SETTING&parentGroupCode=GENERAL&dataKey=TOPUP_SETTING";
    public static final String LIMITS_QUERY = "/limits?customer_id=";
    public static final String TOPUP_SERVICE_QUERY = "&service=mobile.topup";
    public static final String TOPUP_SETTING = "TOPUP_SETTING";
    public static final String TOPUP_PHONE_PACKAGE = "TOPUP_PHONE_PACKAGE";
    public static final String TOPUP_PHONE_PACKAGE_DEFAULT = "TOPUP_PHONE_PACKAGE_DEFAULT";
    public static final String TOPUP_PHONE_FEE = "TOPUP_PHONE_FEE";
    public static final String SETTING_ACTIVE = "ACTIVE";
}
