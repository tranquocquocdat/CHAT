package vn.sacompay.chat.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import vn.sacompay.chat.support.ChatProtocol;

import java.io.IOException;
import java.util.*;

/** Fake identities are available only in explicitly selected fixture profiles. */
@Component
public class DemoSecurity extends OncePerRequestFilter {
    public DemoSecurity(Environment env) {
        if (!env.acceptsProfiles(org.springframework.core.env.Profiles.of("local", "demo")))
            throw new IllegalStateException(
                    "Use the local (default) or demo profile. Production authentication and adapters are not implemented.");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if (!req.getRequestURI().startsWith("/sami/") || "OPTIONS".equals(req.getMethod())) {
            chain.doFilter(req, res);
            return;
        }
        String auth = req.getHeader("Authorization");
        if (auth == null
                || !Set.of(
                                "Bearer demo-alice",
                                "Bearer demo-bob",
                                "Bearer demo-empty",
                                "Bearer demo-duplicate")
                        .contains(auth)) {
            res.setStatus(401);
            res.setContentType(ChatProtocol.JSON_UTF8);
            res.getWriter()
                    .write(
                            "{\"code\":\"UNAUTHORIZED\",\"message\":\"Demo token required.\",\"retryable\":false}");
            return;
        }
        req.setAttribute(ChatProtocol.OWNER_ATTRIBUTE, auth.substring(7));
        chain.doFilter(req, res);
    }
}
