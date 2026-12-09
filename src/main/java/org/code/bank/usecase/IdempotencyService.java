package org.code.bank.usecase;

import java.util.Optional;

import lombok.RequiredArgsConstructor;
import org.code.bank.entity.transaction.Status;
import org.code.bank.entity.transaction.TransactionEntity;
import org.code.bank.entity.transaction.TransactionType;
import org.code.bank.exception.TransactionNotCompletedException;
import org.code.bank.infrastructure.config.TransactionProperties;
import org.code.bank.infrastructure.transaction.TransactionJpaRepository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@Service
public class IdempotencyService {

	private final TransactionJpaRepository transactionJpaRepository;
	private final TransactionProperties transactionProperties;
	private final PlatformTransactionManager transactionManager;

	public Optional<TransactionEntity> claim(String transactionId, TransactionType transactionType) {
		var transactionTemplate = new TransactionTemplate(transactionManager);
		transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

		try {
			return transactionTemplate.execute(status -> Optional.of(
					transactionJpaRepository.saveAndFlush(
							new TransactionEntity(transactionType, transactionId,
									transactionProperties.expirationMinutes()))));
		} catch (DataIntegrityViolationException exception) {
			return Optional.empty();
		}
	}

	public void replayCompleted(String transactionId) {
		transactionJpaRepository.findByTransactionId(transactionId)
				.filter(entity -> Status.incompleteStatuses().contains(entity.getStatus()))
				.map(TransactionEntity::getStatus)
				.ifPresent(status -> {
					throw new TransactionNotCompletedException(transactionId, status);
				});
	}
}
