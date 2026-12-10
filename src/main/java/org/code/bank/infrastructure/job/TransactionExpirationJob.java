package org.code.bank.infrastructure.job;

import java.time.Clock;
import java.time.Instant;

import lombok.RequiredArgsConstructor;
import org.code.bank.entity.transaction.Status;
import org.code.bank.entity.transaction.TransactionEntity;
import org.code.bank.infrastructure.transaction.TransactionJpaRepository;

import org.springframework.resilience.annotation.Retryable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Component
public class TransactionExpirationJob {

	private final TransactionJpaRepository transactionJpaRepository;
	private final Clock clock;

	@Transactional
	@Scheduled(fixedDelayString = "${transaction.expiration-check-delay-ms}")
	public void failExpiredTransactions() {
		transactionJpaRepository.findByStatusAndExpiresAtBefore(Status.IN_PROGRESS, Instant.now(clock))
				.forEach(TransactionEntity::fail);
	}
}
