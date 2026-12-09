package org.code.bank.usecase.creditusecase;

import org.assertj.core.api.Assertions;
import org.code.bank.TestcontainersConfiguration;
import org.code.bank.entity.AccountEntity;
import org.code.bank.entity.transaction.Status;
import org.code.bank.exception.AccountNotFoundException;
import org.code.bank.exception.InvalidAmountException;
import org.code.bank.infrastructure.AccountJpaRepository;
import org.code.bank.infrastructure.AccountTransactionJpaRepository;
import org.code.bank.infrastructure.transaction.TransactionJpaRepository;
import org.code.bank.usecase.dto.BalanceRequest;
import org.code.bank.usecase.CreditUseCase;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(TestcontainersConfiguration.class)
class CreditUseCaseShouldTest {

	@Autowired
	private CreditUseCase creditUseCase;

	@Autowired
	private AccountJpaRepository accountJpaRepository;

	@Autowired

	private TransactionJpaRepository transactionRepository;

	@Autowired
	private AccountTransactionJpaRepository accountTransactionJpaRepository;

	@Test
	void credit_whenAccountExists_increasesBalance() {
		String accountId = "account-1";
		accountJpaRepository.saveAndFlush(new AccountEntity(accountId, 1L));

		creditUseCase.credit(new BalanceRequest(accountId, 12L, "transaction-1"));

		Assertions.assertThat(accountJpaRepository.findByAccountId(accountId))
				.hasValueSatisfying(account -> Assertions.assertThat(account.getAmount())
						.isEqualTo(13L));
		Assertions.assertThat(transactionRepository.findByTransactionId("transaction-1"))
				.hasValueSatisfying(transaction -> Assertions.assertThat(transaction.getStatus())
						.isEqualTo(Status.COMPLETED));
		Assertions.assertThat(accountTransactionJpaRepository.findAll())
				.filteredOn(accountTransaction -> accountTransaction.getTransaction().getTransactionId().equals("transaction-1"))
				.singleElement()
				.satisfies(accountTransaction -> {
					Assertions.assertThat(accountTransaction.getTransferredAmount()).isEqualTo(12L);
					Assertions.assertThat(accountTransaction.getBalanceBefore()).isEqualTo(1L);
				});

	}

	@Test
	void credit_whenTransactionIdIsRepeated_doesNotCreditTwice() {
		String accountId = "account-idempotent";
		BalanceRequest request = new BalanceRequest(accountId, 12L, "transaction-idempotent");
		accountJpaRepository.saveAndFlush(new AccountEntity(accountId, 1L));

		creditUseCase.credit(request);
		creditUseCase.credit(request);

		Assertions.assertThat(accountJpaRepository.findByAccountId(accountId))
				.hasValueSatisfying(account -> Assertions.assertThat(account.getAmount())
						.isEqualTo(13L));
		Assertions.assertThat(transactionRepository.findByTransactionId("transaction-idempotent"))
				.hasValueSatisfying(transaction -> Assertions.assertThat(transaction.getStatus())
						.isEqualTo(Status.COMPLETED));
	}

	@Test
	void credit_whenAccountDoesNotExist_throwsException() {
		Assertions.assertThatThrownBy(() -> creditUseCase.credit(new BalanceRequest("missing-account", 12L, "transaction-2")))
				.isInstanceOf(AccountNotFoundException.class)
				.hasMessage("Account not found: missing-account");
		Assertions.assertThat(transactionRepository.findByTransactionId("transaction-2"))
				.hasValueSatisfying(transaction -> Assertions.assertThat(transaction.getStatus())
						.isEqualTo(Status.IN_PROGRESS));
	}

	@Test
	void credit_whenAmountIsNegative_throwsException() {
		Assertions.assertThatThrownBy(() -> creditUseCase.credit(new BalanceRequest("account-1", -1L, "transaction-3")))
				.isInstanceOf(InvalidAmountException.class);
	}
}
