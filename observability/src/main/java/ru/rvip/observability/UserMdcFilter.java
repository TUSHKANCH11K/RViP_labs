package ru.rvip.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class UserMdcFilter extends OncePerRequestFilter {

    public static final String HEADER_USER_NAME = "X-User-Name";
    public static final String MDC_USER = "user";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String username = request.getHeader(HEADER_USER_NAME);
        if (username != null && !username.isBlank()) {
            MDC.put(MDC_USER, username);
        }
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_USER);
        }
    }
}
