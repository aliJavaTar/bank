package org.code.bank.usecase.transferusecase;

import org.assertj.core.api.Assertions;
import org.code.bank.TestcontainersConfiguration;
import org.code.bank.entity.AccountEntity;
import org.code.bank.entity.AccountTransaction;
import org.code.bank.entity.transaction.Status;
import org.code.bank.exception.InsufficientBalanceException;
import jakarta.validation.ConstraintViolationException;
import org.code.bank.exception.SameAccountTransferException;
import org.code.bank.infrastructure.AccountJpaRepository;
import org.code.bank.infrastructure.AccountTransactionJpaRepository;
import org.code.bank.infrastructure.transaction.TransactionJpaRepository;
import org.code.bank.usecase.TransferUseCase;
import org.code.bank.usecase.dto.TransferRequest;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(TestcontainersConfiguration.class)
class TransferUseCaseShouldTest {

	private static final String TRANSFER_SOURCE_1 = "transfer-source-1";

	private static final String TRANSFER_DESTINATION_1 = "transfer-destination-1";

	private static final String TRANSFER_TRANSACTION_1 = "transfer-transaction-1";

	@Autowired
	private TransferUseCase transferUseCase;

	@Autowired
	private AccountJpaRepository accountJpaRepository;

	@Autowired
	private TransactionJpaRepository transactionJpaRepository;

	@Autowired
	private AccountTransactionJpaRepository accountTransactionJpaRepository;

	@Test
	void transfer_whenAccountsExist_movesTheSameAmountAndSavesBothEntries() {
		accountJpaRepository.saveAndFlush(new AccountEntity(TRANSFER_SOURCE_1, 100L));
		accountJpaRepository.saveAndFlush(new AccountEntity(TRANSFER_DESTINATION_1, 20L));

		transferUseCase.transfer(new TransferRequest(
				TRANSFER_SOURCE_1, TRANSFER_DESTINATION_1, 30L, TRANSFER_TRANSACTION_1));

		assertBalance(TRANSFER_SOURCE_1, 70L);
		assertBalance(TRANSFER_DESTINATION_1, 50L);
		Assertions.assertThat(transactionJpaRepository.findByTransactionId(TRANSFER_TRANSACTION_1))
				.hasValueSatisfying(transaction -> Assertions.assertThat(transaction.getStatus()).isEqualTo(Status.COMPLETED));

		Assertions.assertThat(accountTransactionJpaRepository.findAll())
				.filteredOn(entry -> entry.getTransaction().getTransactionId().equals(TRANSFER_TRANSACTION_1))
				.extracting(entry -> entry.getAccount().getAccountId(), AccountTransaction::getTransferredAmount)
				.containsExactlyInAnyOrder(
						Assertions.tuple(TRANSFER_SOURCE_1, -30L),
						Assertions.tuple(TRANSFER_DESTINATION_1, 30L));
	}

	@Test
	void transfer_whenTransactionIdIsRepeated_doesNotTransferTwice() {
		accountJpaRepository.saveAndFlush(new AccountEntity("transfer-idempotent-source", 100L));
		accountJpaRepository.saveAndFlush(new AccountEntity("transfer-idempotent-destination", 20L));
		TransferRequest request = new TransferRequest(
				"transfer-idempotent-source", "transfer-idempotent-destination", 30L, "transfer-idempotent-transaction");

		transferUseCase.transfer(request);
		transferUseCase.transfer(request);

		assertBalance("transfer-idempotent-source", 70L);
		assertBalance("transfer-idempotent-destination", 50L);
	}

	@Test
	void transfer_whenSourceBalanceIsInsufficient_doesNotChangeEitherBalance() {
		accountJpaRepository.saveAndFlush(new AccountEntity("transfer-insufficient-source", 10L));
		accountJpaRepository.saveAndFlush(new AccountEntity("transfer-insufficient-destination", 20L));

		Assertions.assertThatThrownBy(() -> transferUseCase.transfer(new TransferRequest(
						"transfer-insufficient-source", "transfer-insufficient-destination", 30L,
						"transfer-insufficient-transaction")))
				.isInstanceOf(InsufficientBalanceException.class);

		assertBalance("transfer-insufficient-source", 10L);
		assertBalance("transfer-insufficient-destination", 20L);
	}

	@Test
	void transfer_whenAccountsAreTheSame_rejectsTheRequest() {
		accountJpaRepository.saveAndFlush(new AccountEntity("transfer-same-account", 100L));

		Assertions.assertThatThrownBy(() -> transferUseCase.transfer(new TransferRequest(
						"transfer-same-account", "transfer-same-account", 30L, "transfer-same-account-transaction")))
				.isInstanceOf(SameAccountTransferException.class);

		assertBalance("transfer-same-account", 100L);
		Assertions.assertThat(transactionJpaRepository.findByTransactionId("transfer-same-account-transaction")).isEmpty();
	}

	@Test
	void transfer_whenAmountIsNegative_rejectsTheRequest() {
		Assertions.assertThatThrownBy(() -> transferUseCase.transfer(new TransferRequest(
						"transfer-negative-source", "transfer-negative-destination", -1L, "transfer-negative-transaction")))
				.isInstanceOf(ConstraintViolationException.class);
	}

	private void assertBalance(String accountId, long expectedAmount) {
		Assertions.assertThat(accountJpaRepository.findByAccountId(accountId))
				.hasValueSatisfying(account -> Assertions.assertThat(account.getAmount()).isEqualTo(expectedAmount));
	}
}
