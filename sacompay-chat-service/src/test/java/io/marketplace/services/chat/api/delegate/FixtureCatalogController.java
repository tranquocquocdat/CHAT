package io.marketplace.services.chat.api.delegate;

import io.marketplace.services.chat.client.banking.mock.Fixtures;
import io.marketplace.services.chat.model.api.DemoCatalog;
import io.marketplace.services.chat.utils.ContextUtils;

import lombok.RequiredArgsConstructor;

import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile({"local", "demo", "debug"})
@RequiredArgsConstructor
public class FixtureCatalogController {
    private final Fixtures fixtures;

    @GetMapping("/sami/v1/demo/catalog")
    public ResponseEntity<DemoCatalog> demoCatalog() {
        String customerId = ContextUtils.customerId();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(fixtures.demoCatalog(customerId));
    }
}
