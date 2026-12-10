package org.code.bank.entity.transaction;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.code.bank.entity.AccountTransaction;
import org.code.bank.entity.BaseEntity;
import org.code.bank.infrastructure.transaction.TransactionStatusConverter;
import org.code.bank.infrastructure.transaction.TransactionTypeConverter;

@Entity
@Table(
		name = "transactions",
		uniqueConstraints = {
				@UniqueConstraint(
						name = "uk_transactions_transaction_id",
						columnNames = "transaction_id"
				)
		},
		indexes = {
				@Index(
						name = "idx_transactions_status_expires_at",
						columnList = "status, expires_at"
				)
		}
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TransactionEntity extends BaseEntity {

	@Column(name = "transaction_id", nullable = false, unique = true, updatable = false, length = 100)
	private String transactionId;

	@Convert(converter = TransactionTypeConverter.class)
	@Column(nullable = false)
	private TransactionType type;

	@Convert(converter = TransactionStatusConverter.class)
	@Column(nullable = false)
	private Status status;

	@Column(nullable = false, updatable = false)
	private Instant expiresAt;

	@OneToMany(mappedBy = "transaction")
	private List<AccountTransaction> accountTransactions;

	@Version
	@Column(nullable = false)
	private Long version;


	public TransactionEntity(TransactionType type, String transactionId, int expiration) {
		this.status = Status.IN_PROGRESS;
		this.type = type;
		this.transactionId = transactionId;
		this.expiresAt = Instant.now().plus(expiration, ChronoUnit.MINUTES);
		accountTransactions = new ArrayList<>();
	}


	public void complete() {
		if (Instant.now().isAfter(expiresAt) || !status.equals(Status.IN_PROGRESS)) {
			throw new IllegalStateException("Transaction has expired");
		}
		this.status = Status.COMPLETED;
	}

	public void fail() {
		if (status.equals(Status.IN_PROGRESS)) {
			this.status = Status.FAILED;
		}
	}
}
