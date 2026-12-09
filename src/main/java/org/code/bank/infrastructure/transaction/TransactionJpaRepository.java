package org.code.bank.infrastructure.transaction;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.code.bank.entity.transaction.Status;
import org.code.bank.entity.transaction.TransactionEntity;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionJpaRepository extends JpaRepository<TransactionEntity, Long> {

	Optional<TransactionEntity> findByTransactionId(String transactionId);

	List<TransactionEntity> findByStatusAndExpiresAtBefore(Status status, Instant now);

//	@Lock(LockModeType.PESSIMISTIC_WRITE)
//	@Query("select transaction from TransactionEntity transaction where transaction.id = :id ")
//	Optional<TransactionEntity> findByIdAndStatusForUpdate(@Param("id") Long id, @Param("status") Status status);
}
