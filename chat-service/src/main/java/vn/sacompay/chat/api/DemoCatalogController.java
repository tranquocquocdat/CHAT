package vn.sacompay.chat.api;

import vn.sacompay.chat.demo.DemoCatalog;
import vn.sacompay.chat.demo.Fixtures;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile({"local", "demo"})
@RequestMapping(value = "/sami/v1/demo", produces = "application/json;charset=UTF-8")
public class DemoCatalogController {
    private final Fixtures fixtures;

    DemoCatalogController(Fixtures fixtures) {
        this.fixtures = fixtures;
    }

    @GetMapping("/catalog")
    ResponseEntity<DemoCatalog> catalog(HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(fixtures.demoCatalog((String) request.getAttribute("owner")));
    }
}
