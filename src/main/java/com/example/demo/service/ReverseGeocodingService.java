package com.example.demo.service;

import com.example.demo.dto.ReverseGeocodeResponse;
import com.example.demo.exception.BusinessException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class ReverseGeocodingService {

    private static final Duration CACHE_TTL = Duration.ofMinutes(10);
    private static final Duration NOMINATIM_INTERVAL = Duration.ofSeconds(1);

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String userAgent;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    private Instant lastRequestAt = Instant.EPOCH;

    public ReverseGeocodingService(ObjectMapper objectMapper,
                                   @Value("${app.nominatim.user-agent:NANG-Slingshot-Shop/1.0}") String userAgent) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(8))
                .build();
        this.userAgent = userAgent;
    }

    public ReverseGeocodeResponse reverse(BigDecimal latitude, BigDecimal longitude) {
        if (latitude == null || longitude == null
                || latitude.compareTo(new BigDecimal("-90")) < 0
                || latitude.compareTo(new BigDecimal("90")) > 0
                || longitude.compareTo(new BigDecimal("-180")) < 0
                || longitude.compareTo(new BigDecimal("180")) > 0) {
            throw new BusinessException("Invalid coordinates");
        }

        String key = latitude.setScale(5, java.math.RoundingMode.HALF_UP) + ","
                + longitude.setScale(5, java.math.RoundingMode.HALF_UP);
        CacheEntry cached = cache.get(key);
        if (cached != null && Instant.now().isBefore(cached.expiresAt())) {
            return cached.response();
        }

        synchronized (this) {
            Instant nextAllowed = lastRequestAt.plus(NOMINATIM_INTERVAL);
            long waitMillis = Duration.between(Instant.now(), nextAllowed).toMillis();
            if (waitMillis > 0) {
                try {
                    Thread.sleep(waitMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new BusinessException("Address lookup was interrupted. Please try again.");
                }
            }

            try {
                String lat = URLEncoder.encode(latitude.toPlainString(), StandardCharsets.UTF_8);
                String lon = URLEncoder.encode(longitude.toPlainString(), StandardCharsets.UTF_8);
                URI uri = URI.create("https://nominatim.openstreetmap.org/reverse?"
                        + "format=jsonv2&addressdetails=1&accept-language=km,en&lat=" + lat + "&lon=" + lon);
                HttpRequest request = HttpRequest.newBuilder(uri)
                        .timeout(Duration.ofSeconds(8))
                        .header("Accept", "application/json")
                        .header("User-Agent", userAgent)
                        .GET()
                        .build();

                lastRequestAt = Instant.now();
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    throw new BusinessException("Address lookup is unavailable. You can enter the address manually.");
                }

                JsonNode json = objectMapper.readTree(response.body());
                String displayName = json.path("display_name").asText("");
                if (displayName.isBlank()) {
                    throw new BusinessException("No address was found at this position. Move the pin or enter it manually.");
                }

                ReverseGeocodeResponse result = new ReverseGeocodeResponse(
                        displayName,
                        latitude,
                        longitude);
                cache.put(key, new CacheEntry(result, Instant.now().plus(CACHE_TTL)));
                return result;
            } catch (BusinessException e) {
                throw e;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BusinessException("Address lookup was interrupted. Please try again.");
            } catch (Exception e) {
                throw new BusinessException("Address lookup failed. You can move the pin or enter the address manually.");
            }
        }
    }

    private record CacheEntry(ReverseGeocodeResponse response, Instant expiresAt) {
    }
}
