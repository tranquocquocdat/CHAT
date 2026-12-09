package io.marketplace.services.chat.api.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockServletContext;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;

class InboundMessageContextTest {
    @Test
    void scopedProxyKeepsMessagesIsolatedBetweenRequests() {
        try (AnnotationConfigWebApplicationContext context =
                new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(InboundMessageContext.class);
            context.refresh();
            InboundMessageContext proxy = context.getBean(InboundMessageContext.class);
            ServletRequestAttributes first =
                    new ServletRequestAttributes(new MockHttpServletRequest());
            ServletRequestAttributes second =
                    new ServletRequestAttributes(new MockHttpServletRequest());
            try {
                RequestContextHolder.setRequestAttributes(first);
                InboundMessage inbound = new InboundMessage(null, "first-hash");
                proxy.set(inbound);
                assertThat(proxy.get()).isSameAs(inbound);
                RequestContextHolder.setRequestAttributes(second);
                assertThatThrownBy(proxy::get).isInstanceOf(IllegalStateException.class);
                RequestContextHolder.setRequestAttributes(first);
                assertThat(proxy.get()).isSameAs(inbound);
            } finally {
                first.requestCompleted();
                second.requestCompleted();
                RequestContextHolder.resetRequestAttributes();
            }
        }
    }
}
