package org.code.bank.usecase.debitusecase;

import java.util.List;
import java.util.Arrays;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.assertj.core.api.Assertions;
import org.code.bank.TestcontainersConfiguration;
import org.code.bank.entity.AccountEntity;
import org.code.bank.entity.transaction.Direction;
import org.code.bank.entity.transaction.Status;
import org.code.bank.exception.AccountNotFoundException;
import org.code.bank.exception.InsufficientBalanceException;
import jakarta.validation.ConstraintViolationException;
import org.code.bank.infrastructure.AccountJpaRepository;
import org.code.bank.infrastructure.AccountTransactionJpaRepository;
import org.code.bank.infrastructure.transaction.TransactionJpaRepository;
import org.code.bank.usecase.DebitUseCase;
import org.code.bank.usecase.dto.BalanceRequest;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class DebitUseCaseShouldTest {

	@Autowired
	private DebitUseCase debitUseCase;

	@Autowired
	private AccountJpaRepository accountJpaRepository;

	@Autowired
	private TransactionJpaRepository transactionJpaRepository;

	@Autowired
	private AccountTransactionJpaRepository accountTransactionJpaRepository;

	@Test
	void debit_whenAccountHasEnoughBalance_decreasesBalance() {
		accountJpaRepository.saveAndFlush(new AccountEntity("debit-account-1", 20L));

		debitUseCase.debit(new BalanceRequest("debit-account-1", 12L, "debit-transaction-1"));

		Assertions.assertThat(accountJpaRepository.findByAccountId("debit-account-1"))
				.hasValueSatisfying(account -> Assertions.assertThat(account.getAmount()).isEqualTo(8L));
		Assertions.assertThat(transactionJpaRepository.findByTransactionId("debit-transaction-1"))
				.hasValueSatisfying(transaction -> Assertions.assertThat(transaction.getStatus())
						.isEqualTo(Status.COMPLETED));
		Assertions.assertThat(accountTransactionJpaRepository.findAll())
				.filteredOn(accountTransaction -> accountTransaction.getTransaction().getTransactionId()
						.equals("debit-transaction-1"))
				.singleElement()
				.satisfies(accountTransaction -> {
					Assertions.assertThat(accountTransaction.getTransferredAmount()).isEqualTo(12L);
					Assertions.assertThat(accountTransaction.getDirection())
							.isEqualTo(Direction.DEBIT);
				});
	}

	@Test
	void debit_whenTransactionIdIsRepeated_doesNotDebitTwice() {
		BalanceRequest request = new BalanceRequest("debit-idempotent-account", 12L, "debit-idempotent-transaction");
		accountJpaRepository.saveAndFlush(new AccountEntity("debit-idempotent-account", 20L));

		debitUseCase.debit(request);
		debitUseCase.debit(request);

		Assertions.assertThat(accountJpaRepository.findByAccountId("debit-idempotent-account"))
				.hasValueSatisfying(account -> Assertions.assertThat(account.getAmount()).isEqualTo(8L));
	}

	@Test
	void debit_whenBalanceIsInsufficient_doesNotChangeBalance() {
		accountJpaRepository.saveAndFlush(new AccountEntity("debit-insufficient-account", 10L));

		Assertions.assertThatThrownBy(() -> debitUseCase.debit(
					new BalanceRequest("debit-insufficient-account", 12L, "debit-insufficient-transaction")))
				.isInstanceOf(InsufficientBalanceException.class);

		Assertions.assertThat(accountJpaRepository.findByAccountId("debit-insufficient-account"))
				.hasValueSatisfying(account -> Assertions.assertThat(account.getAmount()).isEqualTo(10L));
		Assertions.assertThat(transactionJpaRepository.findByTransactionId("debit-insufficient-transaction"))
				.hasValueSatisfying(transaction -> Assertions.assertThat(transaction.getStatus())
						.isEqualTo(Status.IN_PROGRESS));
	}

	@Test
	void debit_whenAccountDoesNotExist_throwsException() {
		Assertions.assertThatThrownBy(() -> debitUseCase.debit(
					new BalanceRequest("missing-debit-account", 12L, "debit-missing-account-transaction")))
				.isInstanceOf(AccountNotFoundException.class);
	}

	@Test
	void debit_whenAmountIsNegative_throwsException() {
		Assertions.assertThatThrownBy(() -> debitUseCase.debit(
					new BalanceRequest("debit-account-1", -1L, "debit-negative-transaction")))
				.isInstanceOf(ConstraintViolationException.class);
	}

	@Test
	void debit_whenTwoRequestsRunConcurrently_neverMakesBalanceNegative() throws Exception {
		accountJpaRepository.saveAndFlush(new AccountEntity("debit-concurrent-account", 100L));
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService executorService = Executors.newFixedThreadPool(2);

		try {
			Future<RuntimeException> first = executorService.submit(
					debitRequest("debit-concurrent-1", ready, start));
			Future<RuntimeException> second = executorService.submit(
					debitRequest("debit-concurrent-2", ready, start));
			Assertions.assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
			start.countDown();

			List<RuntimeException> exceptions = Arrays.asList(resultOf(first), resultOf(second));
			Assertions.assertThat(exceptions.stream().filter(Objects::nonNull)).singleElement()
					.isInstanceOf(InsufficientBalanceException.class);
			Assertions.assertThat(accountJpaRepository.findByAccountId("debit-concurrent-account"))
					.hasValueSatisfying(account -> Assertions.assertThat(account.getAmount()).isEqualTo(30L));
		} finally {
			executorService.shutdownNow();
		}
	}

	private Callable<RuntimeException> debitRequest(String transactionId,
			CountDownLatch ready, CountDownLatch start) {
		return () -> {
			ready.countDown();
			start.await();
			try {
				debitUseCase.debit(new BalanceRequest("debit-concurrent-account", 70L, transactionId));
				return null;
			} catch (RuntimeException exception) {
				return exception;
			}
		};
	}

	private RuntimeException resultOf(Future<RuntimeException> future) {
		try {
			return future.get(10, TimeUnit.SECONDS);
		} catch (Exception exception) {
			throw new AssertionError(exception);
		}
	}
}
