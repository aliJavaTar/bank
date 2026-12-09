package org.code.bank.infrastructure.config;


import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "transaction")
public record TransactionProperties(int expirationMinutes) {
}
