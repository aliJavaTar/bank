package org.code.bank.usecase.creditusecase;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;

import org.assertj.core.api.Assertions;
import org.code.bank.TestcontainersConfiguration;
import org.code.bank.entity.AccountEntity;
import org.code.bank.entity.transaction.Direction;
import org.code.bank.entity.transaction.Status;
import org.code.bank.exception.AccountNotFoundException;
import jakarta.validation.ConstraintViolationException;

import org.code.bank.exception.TransactionNotCompletedException;
import org.code.bank.infrastructure.AccountJpaRepository;
import org.code.bank.infrastructure.AccountTransactionJpaRepository;
import org.code.bank.infrastructure.transaction.TransactionJpaRepository;
import org.code.bank.usecase.dto.BalanceRequest;
import org.code.bank.usecase.CreditUseCase;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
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
					Assertions.assertThat(accountTransaction.getDirection())
							.isEqualTo(Direction.CREDIT);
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
				.isInstanceOf(ConstraintViolationException.class);
	}

	@Test
	void credit_whenRequestsRunConcurrently_doesNotLoseUpdates() throws Exception {
		String accountId = "credit-concurrent-account";

		accountJpaRepository.saveAndFlush(
				new AccountEntity(accountId, 1000L));

		runConcurrently(100, index ->
				creditUseCase.credit(new BalanceRequest(
						accountId, 10L, "credit-concurrent-" + index)));

		Assertions.assertThat(accountJpaRepository.findByAccountId(accountId))
				.hasValueSatisfying(account ->
						Assertions.assertThat(account.getAmount())
								.isEqualTo(2000L));
	}

	@Test
	void credit_whenTransactionIdIsRepeatedConcurrently_doesNotCreditTwice()
			throws Exception {

		String accountId = "credit-concurrent-idempotent-account";
		String transactionId = "credit-concurrent-idempotent-transaction";

		accountJpaRepository.saveAndFlush(
				new AccountEntity(accountId, 1000L));

		BalanceRequest request =
				new BalanceRequest(accountId, 100L, transactionId);

		runConcurrently(10, index -> {
			try {
				creditUseCase.credit(request);
			} catch (TransactionNotCompletedException ignored) {
				// Another request is processing the transaction.
			}
		});

		Assertions.assertThat(accountJpaRepository.findByAccountId(accountId))
				.hasValueSatisfying(account ->
						Assertions.assertThat(account.getAmount())
								.isEqualTo(1100L));

		Assertions.assertThat(transactionRepository.findByTransactionId(transactionId))
				.hasValueSatisfying(transaction ->
						Assertions.assertThat(transaction.getStatus())
								.isEqualTo(Status.COMPLETED));

		Assertions.assertThat(accountTransactionJpaRepository.findAll())
				.filteredOn(entry -> entry.getTransaction()
						.getTransactionId().equals(transactionId))
				.hasSize(1);
	}

	private void runConcurrently(int count, IntConsumer operation)
			throws Exception {

		int threads = Math.min(count, 4);

		ExecutorService executorService =
				Executors.newFixedThreadPool(threads);

		CountDownLatch ready = new CountDownLatch(threads);
		CountDownLatch start = new CountDownLatch(1);

		List<Future<Void>> futures = new ArrayList<>();

		try {
			for (int i = 0; i < count; i++) {
				int index = i;

				futures.add(executorService.submit(() -> {
					ready.countDown();
					start.await();
					operation.accept(index);
					return null;
				}));
			}

			Assertions.assertThat(ready.await(5, TimeUnit.SECONDS))
					.isTrue();

			start.countDown();

			for (Future<Void> future : futures) {
				future.get(30, TimeUnit.SECONDS);
			}
		} finally {
			executorService.shutdownNow();
		}
	}
}
