package io.marketplace.services.chat.common.security;

/** Public, fixed test credential. Accepted only by the local/demo authentication mode. */
public final class LocalAccessToken {
    public static final String CUSTOMER_ID = "demo-alice";
    public static final String TOKEN =
            "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJkZW1vLWFsaWNlIiwiY3VzdG9tZXJJZCI6ImRlbW8tYWxpY2UiLCJpc3MiOiJzYW1pLWxvY2FsIiwiaWF0IjoxNzk2MTY5NjAwLCJleHAiOjQxMDI0NDQ4MDB9.DnhE_Gl1wfJIEAoC2LNFK1Uu8d6FfaPTeGAXeU9UEwA";

    private LocalAccessToken() {}
}
