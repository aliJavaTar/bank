package org.code.bank.infrastructure.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.code.bank.entity.transaction.Status;
import org.code.bank.entity.transaction.TransactionEntity;
import org.code.bank.entity.transaction.TransactionType;
import org.code.bank.infrastructure.transaction.TransactionJpaRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;


class TransactionExpirationJobShouldTest {

	private static final Instant NOW = Instant.parse("2026-01-01T12:00:00Z");

	@Test
	void fail_whenTransactionIsExpired() {
		TransactionJpaRepository transactionJpaRepository = Mockito.mock(TransactionJpaRepository.class);
		TransactionEntity transaction = new TransactionEntity(TransactionType.CREDIT, "transaction-1", 2);
		when(transactionJpaRepository.findByStatusAndExpiresAtBefore(Status.IN_PROGRESS, NOW))
				.thenReturn(List.of(transaction));

		TransactionExpirationJob transactionExpirationJob = new TransactionExpirationJob(
				transactionJpaRepository, Clock.fixed(NOW, ZoneOffset.UTC));

		transactionExpirationJob.failExpiredTransactions();

		verify(transactionJpaRepository).findByStatusAndExpiresAtBefore(Status.IN_PROGRESS, NOW);
		assertThat(transaction.getStatus()).isEqualTo(Status.FAILED);
	}
}
