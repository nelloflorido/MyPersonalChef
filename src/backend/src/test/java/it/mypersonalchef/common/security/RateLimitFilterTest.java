package it.mypersonalchef.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import it.mypersonalchef.config.AppProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitFilterTest {

    private static AppProperties props(int max, Duration window) {
        return new AppProperties("2026-01", null, new AppProperties.RateLimit(true, max, window));
    }

    private static int call(RateLimitFilter filter, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        request.setRequestURI("/api/auth/login");
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response.getStatus();
    }

    @Test
    void ipv6AddressesInTheSame64PrefixShareOneBucket() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(props(2, Duration.ofMinutes(1)));
        assertThat(call(filter, "2001:db8:1:2:aaaa::1")).isEqualTo(200);
        assertThat(call(filter, "2001:db8:1:2:bbbb::2")).isEqualTo(200);
        assertThat(call(filter, "2001:db8:1:2:cccc::3")).isEqualTo(429);
        assertThat(call(filter, "2001:db8:1:3::1")).isEqualTo(200); // other /64
        assertThat(RateLimitFilter.clientKey("192.0.2.7")).isEqualTo("192.0.2.7");
        assertThat(RateLimitFilter.clientKey("::ffff:192.0.2.7")).isEqualTo("192.0.2.7");
    }

    @Test
    void tableIsCappedAndNewClientsAreRefusedWhileItIsFull() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(props(5, Duration.ofMinutes(1)), 3);
        assertThat(call(filter, "10.0.0.1")).isEqualTo(200);
        assertThat(call(filter, "10.0.0.2")).isEqualTo(200);
        assertThat(call(filter, "10.0.0.3")).isEqualTo(200);
        assertThat(call(filter, "10.0.0.4")).isEqualTo(429); // new key, table full
        assertThat(call(filter, "10.0.0.1")).isEqualTo(200); // known clients keep working
        assertThat(filter.trackedKeys()).isEqualTo(3);
    }

    @Test
    void expiredEntriesAreSweptAndFreeTheTable() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(props(5, Duration.ofMillis(50)), 2);
        call(filter, "10.0.0.1");
        call(filter, "10.0.0.2");
        assertThat(call(filter, "10.0.0.3")).isEqualTo(429);
        Thread.sleep(120);
        assertThat(call(filter, "10.0.0.3")).isEqualTo(200);
        assertThat(filter.trackedKeys()).isEqualTo(1);
    }
}
