package org.code.bank.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.code.bank.entity.transaction.Direction;
import org.code.bank.entity.transaction.TransactionEntity;
import org.code.bank.infrastructure.DirectionConverter;

@Entity
@Table(
		name = "account_transactions",
		uniqueConstraints = {
				@UniqueConstraint(
						name = "uk_account_transaction",
						columnNames = {"account_id", "transaction_id"}
				)
		},
		indexes = {
				@Index(
						name = "idx_account_transactions_transaction_id",
						columnList = "transaction_id"
				)
		}
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AccountTransaction extends BaseEntity {

	@ManyToOne(optional = false)
	@JoinColumn(name = "account_id", nullable = false)
	private AccountEntity account;

	@ManyToOne(optional = false)
	@JoinColumn(name = "transaction_id", nullable = false)
	private TransactionEntity transaction;

	@Column(nullable = false, name = "transferred-amount")
	private Long transferredAmount;

	@Convert(converter = DirectionConverter.class)
	@Column(nullable = false)
	private Direction direction;


	public AccountTransaction(AccountEntity account, TransactionEntity transaction, Long transferredAmount
			, Direction direction) {
		this.account = account;
		this.transaction = transaction;
		this.transferredAmount = transferredAmount;
		this.direction = direction;
	}
}
