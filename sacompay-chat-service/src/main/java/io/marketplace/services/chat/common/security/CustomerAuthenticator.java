package io.marketplace.services.chat.common.security;

import jakarta.servlet.http.HttpServletRequest;

/** Verifies identity before it is made available in the request context. */
public interface CustomerAuthenticator {
    CurrentCustomer authenticate(HttpServletRequest request);
}
