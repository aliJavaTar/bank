package org.code.bank.infrastructure.config;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(TransactionProperties.class)
public class TransactionConfiguration {

	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}
}
