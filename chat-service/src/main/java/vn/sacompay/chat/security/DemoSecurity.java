package vn.sacompay.chat.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Fake identities are available only in explicitly selected fixture profiles. */
@Component
public class DemoSecurity extends OncePerRequestFilter {
    public DemoSecurity(Environment env) {
        if (!env.acceptsProfiles(org.springframework.core.env.Profiles.of("local", "demo")))
            throw new IllegalStateException(
                    "Choose explicit local/demo profile. Production authentication and adapters are not implemented.");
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
            res.setContentType("application/json;charset=UTF-8");
            res.getWriter()
                    .write(
                            "{\"code\":\"UNAUTHORIZED\",\"message\":\"Demo token required.\",\"retryable\":false}");
            return;
        }
        req.setAttribute("owner", auth.substring(7));
        chain.doFilter(req, res);
    }
}
