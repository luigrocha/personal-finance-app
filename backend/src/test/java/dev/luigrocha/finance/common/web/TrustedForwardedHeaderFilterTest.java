package dev.luigrocha.finance.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UrlPathHelper;

/** Security review #5: forwarded headers only count when they come from a trusted proxy. */
class TrustedForwardedHeaderFilterTest {

    private final TrustedForwardedHeaderFilter filter =
            new TrustedForwardedHeaderFilter(List.of("172.16.0.0/12", "127.0.0.1", " ::1 "));

    @Test
    void theTrustedProxyGivesTheClientAddressAndThePublicOrigin() throws Exception {
        HttpServletRequest seen = run("172.18.0.5", true);
        assertThat(seen.getRemoteAddr()).isEqualTo("203.0.113.9");
        // The Google redirect_uri (ADR 0009) is built from these: host and port of the browser's origin.
        assertThat(seen.getScheme()).isEqualTo("http");
        assertThat(seen.getServerName()).isEqualTo("localhost");
        assertThat(seen.getServerPort()).isEqualTo(8081);
        assertThat(UriComponentsBuilder.fromUriString(seen.getRequestURL().toString()).build().getPort()).isEqualTo(8081);
    }

    @Test
    void anyoneElsesForwardedHeadersAreDropped() throws Exception {
        HttpServletRequest seen = run("192.0.2.10", false);
        assertThat(seen.getRemoteAddr()).isEqualTo("192.0.2.10");
        assertThat(seen.getServerName()).isEqualTo("backend");
        assertThat(seen.getServerPort()).isEqualTo(8080);
        assertThat(seen.getHeader("Forwarded")).isNull();
        assertThat(seen.getHeader("X-Forwarded-For")).isNull();
        assertThat(seen.getHeader("X-Forwarded-Host")).isNull();
        assertThat(seen.getHeader("X-Forwarded-Prefix")).isNull();
        assertThat(new UrlPathHelper().getPathWithinApplication(seen)).isEqualTo("/login/oauth2/code/google");
    }

    @Test
    void matchesIpv4AndIpv6AndRejectsGarbage() {
        assertThat(filter.isTrusted("127.0.0.1")).isTrue();
        assertThat(filter.isTrusted("0:0:0:0:0:0:0:1")).isTrue();
        assertThat(filter.isTrusted("172.31.255.1")).isTrue();
        assertThat(filter.isTrusted("172.32.0.1")).isFalse();
        assertThat(filter.isTrusted("not-an-ip")).isFalse();
        assertThat(filter.isTrusted(null)).isFalse();
    }

    @Test
    void theDefaultTrustsOnlyLoopback() {
        // Security review 2, N5: the default used to trust every private range (other containers, LANs).
        var yaml = new org.springframework.beans.factory.config.YamlPropertiesFactoryBean();
        yaml.setResources(new org.springframework.core.io.ClassPathResource("application.yml"));
        String value = yaml.getObject().getProperty("app.trusted-proxies");
        assertThat(value).isEqualTo("${APP_TRUSTED_PROXIES:127.0.0.1,::1}");

        TrustedForwardedHeaderFilter defaults = new TrustedForwardedHeaderFilter(List.of("127.0.0.1", "::1", " "));
        assertThat(defaults.trustedProxies()).containsExactly("127.0.0.1", "::1");
        assertThat(defaults.isTrusted("127.0.0.1")).isTrue();
        assertThat(defaults.isTrusted("0:0:0:0:0:0:0:1")).isTrue();
        assertThat(defaults.isTrusted("127.0.0.2")).isFalse();
        assertThat(defaults.isTrusted("172.18.0.1")).isFalse(); // Docker's bridge gateway (host → published port)
        assertThat(defaults.isTrusted("10.0.0.5")).isFalse();
        assertThat(defaults.isTrusted("192.168.1.20")).isFalse();
        assertThat(defaults.isTrusted("fd00::1")).isFalse();

        // docker-compose.yml: only nginx's fixed address on the compose network
        TrustedForwardedHeaderFilter compose = new TrustedForwardedHeaderFilter(List.of("172.28.0.10"));
        assertThat(compose.isTrusted("172.28.0.10")).isTrue();
        assertThat(compose.isTrusted("172.28.0.11")).isFalse(); // another container on the same network
        assertThat(compose.isTrusted("172.28.0.1")).isFalse(); // the gateway: traffic from the host
    }

    @Test
    void refusesToStartWithTheFrameworkStrategy() {
        MockEnvironment env = new MockEnvironment().withProperty("server.forward-headers-strategy", "framework");
        assertThatThrownBy(() -> new ForwardedHeadersConfig().trustedForwardedHeaderFilter(List.of("127.0.0.1"), env))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("app.trusted-proxies");
    }

    /** @param viaNginx headers as nginx sends them (backend-proxy.inc clears Forwarded and X-Forwarded-Prefix) */
    private HttpServletRequest run(String remoteAddr, boolean viaNginx) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        request.setRemoteAddr(remoteAddr);
        request.setServerName("backend");
        request.setServerPort(8080);
        if (!viaNginx) {
            request.addHeader("Forwarded", "for=10.9.9.9;host=evil.example");
            request.addHeader("X-Forwarded-Prefix", "/evil");
        }
        request.addHeader("X-Forwarded-For", "203.0.113.9");
        request.addHeader("X-Forwarded-Proto", "http");
        request.addHeader("X-Forwarded-Host", "localhost:8081");
        AtomicReference<HttpServletRequest> seen = new AtomicReference<>();
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
                seen.set((HttpServletRequest) req);
            }
        });
        return seen.get();
    }
}
