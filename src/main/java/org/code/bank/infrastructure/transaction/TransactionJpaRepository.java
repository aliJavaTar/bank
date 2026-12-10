package org.code.bank.infrastructure.transaction;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.code.bank.entity.transaction.Status;
import org.code.bank.entity.transaction.TransactionEntity;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface TransactionJpaRepository extends JpaRepository<TransactionEntity, Long> {

	Optional<TransactionEntity> findByTransactionId(String transactionId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	List<TransactionEntity> findByStatusAndExpiresAtBefore(Status status, Instant now);
}
