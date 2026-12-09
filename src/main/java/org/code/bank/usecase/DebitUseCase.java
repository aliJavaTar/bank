package org.code.bank.usecase;

import java.util.Optional;

import lombok.RequiredArgsConstructor;
import org.code.bank.entity.AccountEntity;
import org.code.bank.entity.AccountTransaction;
import org.code.bank.entity.transaction.TransactionEntity;
import org.code.bank.entity.transaction.TransactionType;
import org.code.bank.exception.AccountNotFoundException;
import org.code.bank.exception.InsufficientBalanceException;
import org.code.bank.infrastructure.AccountJpaRepository;
import org.code.bank.infrastructure.AccountTransactionJpaRepository;
import org.code.bank.infrastructure.transaction.TransactionJpaRepository;
import org.code.bank.usecase.dto.BalanceRequest;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Service
public class DebitUseCase {

	private final AccountJpaRepository accountJpaRepository;
	private final TransactionJpaRepository transactionJpaRepository;
	private final AccountTransactionJpaRepository accountTransactionJpaRepository;
	private final IdempotencyService idempotencyService;

	@Transactional
	public void debit(BalanceRequest request) {
		AccountEntity.validateAmount(request.amount());

		Optional<TransactionEntity> transaction = idempotencyService.claim(request.transactionId(), TransactionType.DEBIT);
		if (transaction.isEmpty()) {
			idempotencyService.replayCompleted(request.transactionId());
			return;
		}

		AccountEntity account = accountJpaRepository.findByAccountId(request.accountId())
				.orElseThrow(() -> new AccountNotFoundException(request.accountId()));
		long amountBefore = account.getAmount();
		if (accountJpaRepository.decreaseBalanceIfSufficient(request.accountId(), request.amount()) == 0) {
			throw new InsufficientBalanceException(request.accountId(), request.amount());
		}

		transaction.get().complete();
		TransactionEntity transactionEntity = transactionJpaRepository.save(transaction.get());
		accountTransactionJpaRepository.save(new AccountTransaction(account, transactionEntity, request.amount(), amountBefore));
	}
}
