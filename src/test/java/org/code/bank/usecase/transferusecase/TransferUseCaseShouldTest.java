package org.code.bank.usecase.transferusecase;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import jakarta.validation.ConstraintViolationException;

import org.assertj.core.api.Assertions;
import org.code.bank.TestcontainersConfiguration;
import org.code.bank.entity.AccountEntity;
import org.code.bank.entity.AccountTransaction;
import org.code.bank.entity.transaction.Direction;
import org.code.bank.entity.transaction.Status;
import org.code.bank.exception.InsufficientBalanceException;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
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
		accountJpaRepository.saveAndFlush(
				new AccountEntity(TRANSFER_SOURCE_1, 100L));

		accountJpaRepository.saveAndFlush(
				new AccountEntity(TRANSFER_DESTINATION_1, 20L));

		transferUseCase.transfer(new TransferRequest(
				TRANSFER_SOURCE_1,
				TRANSFER_DESTINATION_1,
				30L,
				TRANSFER_TRANSACTION_1));

		assertBalance(TRANSFER_SOURCE_1, 70L);
		assertBalance(TRANSFER_DESTINATION_1, 50L);

		Assertions.assertThat(
						transactionJpaRepository.findByTransactionId(TRANSFER_TRANSACTION_1))
				.hasValueSatisfying(transaction ->
						Assertions.assertThat(transaction.getStatus())
								.isEqualTo(Status.COMPLETED));

		Assertions.assertThat(accountTransactionJpaRepository.findAll())
				.filteredOn(entry -> entry.getTransaction()
						.getTransactionId()
						.equals(TRANSFER_TRANSACTION_1))
				.extracting(
						entry -> entry.getAccount()
								.getAccountId(),
						AccountTransaction::getTransferredAmount,
						AccountTransaction::getDirection
				)
				.containsExactlyInAnyOrder(
						Assertions.tuple(
								TRANSFER_SOURCE_1, 30L, Direction.DEBIT),
						Assertions.tuple(
								TRANSFER_DESTINATION_1, 30L, Direction.CREDIT)
				);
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

	@Test
	void transfer_whenRequestsRunInOppositeDirections_doesNotDeadlock()
			throws Exception {

		String source = "transfer-concurrent-source";
		String destination = "transfer-concurrent-destination";

		accountJpaRepository.saveAndFlush(
				new AccountEntity(source, 1000L));

		accountJpaRepository.saveAndFlush(
				new AccountEntity(destination, 1000L));

		ExecutorService executorService = Executors.newFixedThreadPool(2);

		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);

		try {
			Future<Void> first = executorService.submit(() -> {
				ready.countDown();
				start.await();

				transferUseCase.transfer(new TransferRequest(
						source, destination, 100L, "transfer-concurrent-1"));

				return null;
			});

			Future<Void> second = executorService.submit(() -> {
				ready.countDown();
				start.await();

				transferUseCase.transfer(new TransferRequest(
						destination, source, 50L, "transfer-concurrent-2"));

				return null;
			});

			Assertions.assertThat(ready.await(5, TimeUnit.SECONDS))
					.isTrue();

			start.countDown();

			first.get(10, TimeUnit.SECONDS);
			second.get(10, TimeUnit.SECONDS);

			assertBalance(source, 950L);
			assertBalance(destination, 1050L);

			Assertions.assertThat(transactionJpaRepository
							.findByTransactionId("transfer-concurrent-1"))
					.hasValueSatisfying(transaction ->
							Assertions.assertThat(transaction.getStatus())
									.isEqualTo(Status.COMPLETED));

			Assertions.assertThat(transactionJpaRepository
							.findByTransactionId("transfer-concurrent-2"))
					.hasValueSatisfying(transaction ->
							Assertions.assertThat(transaction.getStatus())
									.isEqualTo(Status.COMPLETED));

		} finally {
			executorService.shutdownNow();
		}
	}

	@Test
	void transfer_whenDestinationCreditFails_rollsBackBothBalances() {
		String source = "transfer-rollback-source";
		String destination = "transfer-rollback-destination";
		String transactionId = "transfer-rollback-transaction";

		accountJpaRepository.saveAndFlush(
				new AccountEntity(source, 100L));

		accountJpaRepository.saveAndFlush(
				new AccountEntity(destination, Long.MAX_VALUE));

		Assertions.assertThatThrownBy(() ->
						transferUseCase.transfer(new TransferRequest(
								source, destination, 10L, transactionId)))
				.isInstanceOf(DataIntegrityViolationException.class);

		assertBalance(source, 100L);
		assertBalance(destination, Long.MAX_VALUE);

		Assertions.assertThat(transactionJpaRepository
						.findByTransactionId(transactionId))
				.hasValueSatisfying(transaction ->
						Assertions.assertThat(transaction.getStatus())
								.isEqualTo(Status.IN_PROGRESS));

		Assertions.assertThat(accountTransactionJpaRepository.findAll())
				.filteredOn(entry -> entry.getTransaction()
						.getTransactionId().equals(transactionId))
				.isEmpty();
	}
}
