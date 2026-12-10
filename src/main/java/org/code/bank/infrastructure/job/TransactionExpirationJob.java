package org.code.bank.infrastructure.job;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.code.bank.entity.transaction.Status;
import org.code.bank.entity.transaction.TransactionEntity;
import org.code.bank.infrastructure.transaction.TransactionJpaRepository;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Component
@Slf4j
public class TransactionExpirationJob {

	private final TransactionJpaRepository transactionJpaRepository;
	private final Clock clock;

	@Transactional
	@Scheduled(fixedDelayString = "${transaction.expiration-check-delay-ms}")
	public void failExpiredTransactions() {
		List<TransactionEntity> expiredTransactions =
				transactionJpaRepository.findByStatusAndExpiresAtBefore(Status.IN_PROGRESS, Instant.now(clock));
		if (!expiredTransactions.isEmpty()) {

			log.warn("Processing expired transactions: count={}",
					expiredTransactions.size());

			expiredTransactions.forEach(TransactionEntity::fail);
		}
	}
}
