package io.marketplace.services.chat.common.security;

import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.context.RequestContext;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Profile({"local", "demo", "debug"})
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class FixtureContextFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String customerId = request.getHeader("X-Test-CustomerId");
        if (customerId != null) {
            request.setAttribute(
                    RequestContext.ATTRIBUTE,
                    RequestContext.builder()
                            .customerId(customerId)
                            .userName(ChatProtocol.MOCK_USER_NAME)
                            .build());
        }
        chain.doFilter(request, response);
    }
}
