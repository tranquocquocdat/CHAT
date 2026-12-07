package io.marketplace.services.chat.common.request;

import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;

/** Raw-decoded message and hash belong to one HTTP request only. */
@Component
@RequestScope
public class InboundMessageContext {
    private InboundMessage message;

    public void set(InboundMessage message) {
        this.message = message;
    }

    public InboundMessage get() {
        if (message == null) {
            throw new IllegalStateException("Strict chat request was not decoded");
        }
        return message;
    }
}
