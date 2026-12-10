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
import org.code.bank.exception.InsufficientBalanceException;
import org.code.bank.exception.SameAccountTransferException;
import org.code.bank.infrastructure.AccountJpaRepository;
import org.code.bank.infrastructure.AccountTransactionJpaRepository;
import org.code.bank.infrastructure.transaction.TransactionJpaRepository;
import org.code.bank.usecase.dto.TransferRequest;
import org.code.bank.usecase.transfer.model.LockedAccounts;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@RequiredArgsConstructor
@Service
@Validated
public class TransferUseCase {

	private final AccountJpaRepository accountJpaRepository;
	private final TransactionJpaRepository transactionJpaRepository;
	private final AccountTransactionJpaRepository accountTransactionJpaRepository;
	private final IdempotencyService idempotencyService;

	@Transactional
	public void transfer(@NotNull @Valid TransferRequest request) {
		AccountEntity.validateAmount(request.amount());
		validateDifferentAccounts(request.sourceAccountId(), request.destinationAccountId());

		Optional<TransactionEntity> transaction = idempotencyService.claim(
				request.transactionId(), TransactionType.TRANSFER);
		if (transaction.isEmpty()) {
			idempotencyService.replayCompleted(request.transactionId());
			return;
		}

		LockedAccounts accounts = lockAccountsInDeterministicOrder(request);

		if (accountJpaRepository.decreaseBalanceIfSufficient(request.sourceAccountId(), request.amount()) == 0) {
			throw new InsufficientBalanceException(request.sourceAccountId(), request.amount());
		}
		accountJpaRepository.increaseBalance(request.destinationAccountId(), request.amount());

		transaction.ifPresent(TransactionEntity::complete);
		TransactionEntity transactionEntity = transactionJpaRepository.save(transaction.get());
		accountTransactionJpaRepository.save(
				new AccountTransaction(accounts.source(), transactionEntity, request.amount(), Direction.DEBIT));
		accountTransactionJpaRepository.save(
				new AccountTransaction(accounts.destination(), transactionEntity, request.amount(),Direction.CREDIT));
	}

	private LockedAccounts lockAccountsInDeterministicOrder(TransferRequest request) {
		boolean sourceComesFirst = request.sourceAccountId().compareTo(request.destinationAccountId()) < 0;
		String firstAccountId = sourceComesFirst ? request.sourceAccountId() : request.destinationAccountId();
		String secondAccountId = sourceComesFirst ? request.destinationAccountId() : request.sourceAccountId();

		AccountEntity first = lockAccount(firstAccountId);
		AccountEntity second = lockAccount(secondAccountId);
		return sourceComesFirst ? new LockedAccounts(first, second) : new LockedAccounts(second, first);
	}

	private AccountEntity lockAccount(String accountId) {
		return accountJpaRepository.findByAccountIdForUpdate(accountId)
				.orElseThrow(() -> new AccountNotFoundException(accountId));
	}

	private void validateDifferentAccounts(String sourceAccountId, String destinationAccountId) {
		if (sourceAccountId.equals(destinationAccountId)) {
			throw new SameAccountTransferException(sourceAccountId);
		}
	}
}
