package com.devicemon.common.tracing;

import com.devicemon.common.security.CurrentUser;
import com.devicemon.common.security.KeycloakJwtConverter;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Tags the request span with who called (user id, roles, organization), so a trace in Jaeger
 * answers "which user hit this error". Only ids, never e-mail or names (no PII in traces).
 */
@RequiredArgsConstructor
public class CurrentUserTracingInterceptor implements HandlerInterceptor {

    private final ObjectProvider<Tracer> tracer;

    @Override
    public boolean preHandle(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                             @NonNull Object handler) {
        Tracer t = tracer.getIfAvailable();
        Span span = t == null ? null : t.currentSpan();
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (span != null && auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            CurrentUser user = KeycloakJwtConverter.toCurrentUser(jwt);
            span.tag("enduser.id", user.id().toString());
            span.tag("enduser.role", String.join(",", new TreeSet<>(user.roles())));
            if (user.customerOrgId() != null) {
                span.tag("enduser.customer_org_id", user.customerOrgId().toString());
            }
        }
        return true;
    }
}
