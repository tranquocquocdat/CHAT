package io.marketplace.services.chat.api.delegate;

import io.marketplace.services.chat.api.DemoApiDelegate;
import io.marketplace.services.chat.common.security.CurrentCustomer;
import io.marketplace.services.chat.model.api.DemoCatalog;
import io.marketplace.services.chat.service.mock.Fixtures;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

@Service
@Profile({"local", "demo"})
@RequiredArgsConstructor
public class DemoApiDelegateImpl implements DemoApiDelegate {
    private final Fixtures fixtures;
    private final HttpServletRequest request;

    @Override
    public ResponseEntity<DemoCatalog> demoCatalog() {
        String customerId = CurrentCustomer.customerId(request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(fixtures.demoCatalog(customerId));
    }
}
