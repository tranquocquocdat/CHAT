package vn.sacompay.chat.api.delegate;

import vn.sacompay.chat.security.CurrentCustomer;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.generated.api.DemoApiDelegate;
import vn.sacompay.chat.generated.model.DemoCatalog;
import vn.sacompay.chat.support.ChatProtocol;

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
