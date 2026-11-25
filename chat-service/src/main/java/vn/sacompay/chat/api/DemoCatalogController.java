package vn.sacompay.chat.api;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import vn.sacompay.chat.demo.DemoCatalog;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.support.ChatProtocol;

@RestController
@Profile({"local", "demo"})
@RequestMapping(value = "/sami/v1/demo", produces = ChatProtocol.JSON_UTF8)
public class DemoCatalogController {
    private final Fixtures fixtures;

    DemoCatalogController(Fixtures fixtures) {
        this.fixtures = fixtures;
    }

    @GetMapping("/catalog")
    ResponseEntity<DemoCatalog> catalog(HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(
                        fixtures.demoCatalog(
                                (String) request.getAttribute(ChatProtocol.OWNER_ATTRIBUTE)));
    }
}
