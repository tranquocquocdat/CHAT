package io.marketplace.services.chat.common.constant;

public final class MockBankingContract {
    private MockBankingContract() {}

    public static final String BANKING_PREFIX = "/mock/banking/v1";
    public static final String BANKS_PATH = "/banks";
    public static final String BENEFICIARIES_QUERY = "/beneficiaries?customer_id=";
    public static final String ACCOUNTS_QUERY = "/accounts?customer_id=";
    public static final String NAME_INQUIRY_PATH = "/name-inquiry";
    public static final String LIMITS_QUERY = "/limits?customer_id=";
    public static final String TOPUP_SERVICE_QUERY = "&service=mobile.topup";
}
