package io.marketplace.services.chat.common.request;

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
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(InboundMessageContext.class);
            context.refresh();
            var proxy = context.getBean(InboundMessageContext.class);
            var first = new ServletRequestAttributes(new MockHttpServletRequest());
            var second = new ServletRequestAttributes(new MockHttpServletRequest());
            try {
                RequestContextHolder.setRequestAttributes(first);
                var inbound = new InboundMessage(null, "first-hash");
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
