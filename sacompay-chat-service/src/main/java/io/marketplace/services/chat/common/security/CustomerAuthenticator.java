package io.marketplace.services.chat.common.security;

import jakarta.servlet.http.HttpServletRequest;

public interface CustomerAuthenticator {
    CurrentCustomer authenticate(HttpServletRequest request);
}
