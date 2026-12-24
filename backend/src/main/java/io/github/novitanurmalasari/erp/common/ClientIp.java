package io.github.novitanurmalasari.erp.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * The caller's address. Behind nginx, Tomcat's RemoteIpValve
 * ({@code server.forward-headers-strategy: native}) has already replaced the proxy's address
 * with the one nginx put in X-Forwarded-For, which nginx overwrites, so a client cannot
 * choose it.
 */
public final class ClientIp {

    private ClientIp() {
    }

    public static String current() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            return request.getRemoteAddr();
        }
        return "internal";
    }
}
