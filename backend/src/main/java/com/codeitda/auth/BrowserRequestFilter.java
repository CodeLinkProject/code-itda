package com.codeitda.auth;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

// A cross-origin form cannot add this header. Cross-origin fetch requires
// a CORS preflight, which this server does not grant.
public class BrowserRequestFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if ("POST".equals(request.getMethod()) && request.getRequestURI().substring(request.getContextPath().length()).startsWith("/api/v1/auth/")
                && !"web".equals(request.getHeader("X-CodeItda-Request"))) {
            response.setStatus(403);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":\"INVALID_BROWSER_REQUEST\",\"message\":\"요청 출처를 확인할 수 없습니다.\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
