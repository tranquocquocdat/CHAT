package vn.sacompay.chat.security;

import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import vn.sacompay.chat.support.ApiException;

/** Identity established by the token filter, never by request JSON or identity headers. */
public record CurrentCustomer(String customerId) implements Principal {
    public CurrentCustomer {
        if (customerId == null
                || customerId.isBlank()
                || customerId.length() > 64
                || !customerId.equals(customerId.strip()))
            throw new IllegalArgumentException("Invalid customerId claim");
    }

    @Override
    public String getName() {
        return customerId;
    }

    public static String customerId(HttpServletRequest request) {
        if (request.getUserPrincipal() instanceof CurrentCustomer customer)
            return customer.customerId();
        throw new ApiException(401, "UNAUTHORIZED", "Authenticated customerId is required.", false);
    }
}
