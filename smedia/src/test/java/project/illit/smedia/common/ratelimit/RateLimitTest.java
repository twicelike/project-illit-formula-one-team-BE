package project.illit.smedia.common.ratelimit;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import project.illit.smedia.common.exception.TooManyRequestsException;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RateLimitTest {

    @Test
    void slidingWindowStore_allowsUpToLimitAndBlocksExcess() {
        InMemorySlidingWindowRateLimitStore store = new InMemorySlidingWindowRateLimitStore();

        RateLimitResult r1 = store.consume("login:ip:127.0.0.1", 2, 60);
        RateLimitResult r2 = store.consume("login:ip:127.0.0.1", 2, 60);
        RateLimitResult r3 = store.consume("login:ip:127.0.0.1", 2, 60);
        RateLimitResult otherIp = store.consume("login:ip:10.0.0.1", 2, 60);

        assertThat(r1.allowed()).isTrue();
        assertThat(r1.remaining()).isEqualTo(1);
        assertThat(r2.allowed()).isTrue();
        assertThat(r2.remaining()).isZero();
        assertThat(r3.allowed()).isFalse();
        assertThat(r3.retryAfterSeconds()).isGreaterThanOrEqualTo(1L);
        assertThat(otherIp.allowed()).isTrue();
    }

    @Test
    void interceptor_setsHeadersAndThrowsTooManyRequestsOnLimitExceeded() throws Exception {
        InMemorySlidingWindowRateLimitStore store = new InMemorySlidingWindowRateLimitStore();
        RateLimitInterceptor interceptor = new RateLimitInterceptor(store, true, 120, 60);

        DummyController controller = new DummyController();
        Method method = DummyController.class.getMethod("limitedEndpoint");
        HandlerMethod handlerMethod = new HandlerMethod(controller, method);

        MockHttpServletRequest req1 = new MockHttpServletRequest("POST", "/api/v1/test");
        req1.setRemoteAddr("192.168.1.10");
        MockHttpServletResponse res1 = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(req1, res1, handlerMethod)).isTrue();
        assertThat(res1.getHeader(RateLimitInterceptor.HEADER_LIMIT)).isEqualTo("2");
        assertThat(res1.getHeader(RateLimitInterceptor.HEADER_REMAINING)).isEqualTo("1");

        MockHttpServletResponse res2 = new MockHttpServletResponse();
        assertThat(interceptor.preHandle(req1, res2, handlerMethod)).isTrue();
        assertThat(res2.getHeader(RateLimitInterceptor.HEADER_REMAINING)).isEqualTo("0");

        MockHttpServletResponse res3 = new MockHttpServletResponse();
        assertThatThrownBy(() -> interceptor.preHandle(req1, res3, handlerMethod))
                .isInstanceOf(TooManyRequestsException.class);
        assertThat(res3.getHeader("Retry-After")).isNotBlank();
    }

    @Test
    void interceptor_ignoresSpoofedForwardedHeadersForSameRemoteAddr() throws Exception {
        InMemorySlidingWindowRateLimitStore store = new InMemorySlidingWindowRateLimitStore();
        RateLimitInterceptor interceptor = new RateLimitInterceptor(store, true, 120, 60);

        DummyController controller = new DummyController();
        HandlerMethod handlerMethod = new HandlerMethod(controller, DummyController.class.getMethod("limitedEndpoint"));

        MockHttpServletRequest req1 = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        req1.setRemoteAddr("198.51.100.25");
        req1.addHeader("X-Forwarded-For", "1.1.1.1");
        assertThat(interceptor.preHandle(req1, new MockHttpServletResponse(), handlerMethod)).isTrue();

        MockHttpServletRequest req2 = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        req2.setRemoteAddr("198.51.100.25");
        req2.addHeader("X-Forwarded-For", "2.2.2.2");
        assertThat(interceptor.preHandle(req2, new MockHttpServletResponse(), handlerMethod)).isTrue();

        MockHttpServletRequest req3 = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        req3.setRemoteAddr("198.51.100.25");
        req3.addHeader("X-Forwarded-For", "3.3.3.3");
        req3.addHeader("X-Real-IP", "4.4.4.4");
        assertThatThrownBy(() -> interceptor.preHandle(req3, new MockHttpServletResponse(), handlerMethod))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void slidingWindowStore_evictsSingleHitStaleBuckets() {
        InMemorySlidingWindowRateLimitStore store = new InMemorySlidingWindowRateLimitStore();
        store.consume("login:ip:203.0.113.10", 5, 60);
        assertThat(store.activeBucketCount()).isEqualTo(1);

        store.evictStaleForTest(System.currentTimeMillis() + 15 * 60 * 1000L);
        assertThat(store.activeBucketCount()).isZero();
    }

    static class DummyController {
        @RateLimit(limit = 2, windowSeconds = 60, keyType = RateLimit.KeyType.IP)
        public void limitedEndpoint() {
        }
    }
}
