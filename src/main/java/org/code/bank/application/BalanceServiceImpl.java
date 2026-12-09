package org.code.bank.application;

import org.code.bank.entity.AccountEntity;
import org.code.bank.exception.AccountNotFoundException;
import org.code.bank.infrastructure.AccountJpaRepository;
import org.code.bank.usecase.CreditUseCase;
import org.code.bank.usecase.DebitUseCase;
import org.code.bank.usecase.TransferUseCase;
import org.code.bank.usecase.dto.BalanceRequest;
import org.code.bank.usecase.dto.TransferRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

@RequiredArgsConstructor
@Service
public class BalanceServiceImpl implements BalanceService {

	private final CreditUseCase creditUseCase;
	private final DebitUseCase debitUseCase;
	private final TransferUseCase transferUseCase;
    private final AccountJpaRepository accountJpaRepository;
	@Override
	public void credit(String accountId, long amount, String transactionId) {
		creditUseCase.credit(new BalanceRequest(accountId, amount, transactionId));
	}

	@Override
	public void debit(String accountId, long amount, String transactionId) {
		debitUseCase.debit(new BalanceRequest(accountId, amount, transactionId));
	}

	@Override
	public void transfer(String sourceAccountId, String destinationAccountId, long amount, String transactionId) {
		transferUseCase.transfer(new TransferRequest(sourceAccountId, destinationAccountId, amount, transactionId));
	}

	@Override
	public long getBalance(String accountId) {
		return accountJpaRepository.findByAccountId(accountId)
				.map(AccountEntity::getAmount)
				.orElseThrow(()-> new AccountNotFoundException(accountId));
	}
}
