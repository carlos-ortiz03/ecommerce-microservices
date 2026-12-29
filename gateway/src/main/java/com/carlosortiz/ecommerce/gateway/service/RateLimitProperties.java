package com.carlosortiz.ecommerce.gateway.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("rate-limit")
public record RateLimitProperties(int requestsPerMinute, int credentialAttemptsPerMinute) {
}
