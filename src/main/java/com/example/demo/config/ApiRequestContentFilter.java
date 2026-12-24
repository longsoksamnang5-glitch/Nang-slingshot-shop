package com.example.demo.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Component
public class ApiRequestContentFilter extends OncePerRequestFilter {
    private static final List<String> RETIRED_AUCTION_API_PATHS = List.of(
            "/api/auctions",
            "/api/auction-winners",
            "/api/admin/auctions",
            "/api/admin/auction-winners",
            "/api/me/auction-bids",
            "/api/me/auction-wins");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        String method = request.getMethod();
        String applicationPath = path.substring(request.getContextPath().length());
        if (isRetiredAuctionPath(applicationPath)) {
            filterChain.doFilter(request, response);
            return;
        }
        if (path.startsWith(request.getContextPath() + "/api/")
                && ("POST".equalsIgnoreCase(method)
                || "PUT".equalsIgnoreCase(method)
                || "PATCH".equalsIgnoreCase(method))) {
            String contentType = request.getContentType();
            boolean json = contentType != null
                    && contentType.toLowerCase().startsWith("application/json");
            boolean multipart = contentType != null
                    && contentType.toLowerCase().startsWith("multipart/");
            if (!json && !multipart) {
                response.setStatus(HttpServletResponse.SC_UNSUPPORTED_MEDIA_TYPE);
                response.setContentType("application/json");
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                response.getWriter().write("""
                        {"timestamp":"%s","status":415,"error":"Unsupported Media Type","message":"Use application/json or multipart/form-data","errors":[]}
                        """.formatted(java.time.Instant.now()));
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private static boolean isRetiredAuctionPath(String path) {
        return RETIRED_AUCTION_API_PATHS.stream()
                .anyMatch(base -> path.equals(base) || path.startsWith(base + "/"));
    }
}
