package org.code.bank.usecase;

import java.util.Optional;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import lombok.RequiredArgsConstructor;
import org.code.bank.entity.AccountEntity;
import org.code.bank.entity.AccountTransaction;
import org.code.bank.entity.transaction.Direction;
import org.code.bank.entity.transaction.TransactionEntity;
import org.code.bank.entity.transaction.TransactionType;
import org.code.bank.exception.AccountNotFoundException;
import org.code.bank.infrastructure.AccountJpaRepository;
import org.code.bank.infrastructure.AccountTransactionJpaRepository;
import org.code.bank.infrastructure.transaction.TransactionJpaRepository;
import org.code.bank.usecase.dto.BalanceRequest;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@RequiredArgsConstructor
@Service
@Validated
public class CreditUseCase {

	private final AccountJpaRepository accountJpaRepository;
	private final TransactionJpaRepository transactionJpaRepository;
	private final AccountTransactionJpaRepository accountTransactionJpaRepository;
	private final IdempotencyService idempotencyService;

	@Transactional
	public void credit(@NotNull @Valid BalanceRequest request) {
		AccountEntity.validateAmount(request.amount());

		Optional<TransactionEntity> transaction =
				idempotencyService.claim(request.transactionId(), TransactionType.CREDIT);
		if (transaction.isEmpty()) {
			idempotencyService.replayCompleted(request.transactionId());
			return;
		}

		AccountEntity account = accountJpaRepository.findByAccountId(request.accountId())
				.orElseThrow(() -> new AccountNotFoundException(request.accountId()));
		accountJpaRepository.increaseBalance(request.accountId(), request.amount());
		transaction.ifPresent(TransactionEntity::complete);
		TransactionEntity transactionEntity = transactionJpaRepository.save(transaction.get());
		accountTransactionJpaRepository.save(new AccountTransaction(account, transactionEntity, request.amount(), Direction.CREDIT));
	}
}
