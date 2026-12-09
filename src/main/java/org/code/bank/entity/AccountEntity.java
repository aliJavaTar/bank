package org.code.bank.entity;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;


import org.code.bank.exception.InvalidAmountException;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "accounts", check = @CheckConstraint(constraint = "amount >= 0"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AccountEntity extends BaseEntity {

	@Column(nullable = false, unique = true, updatable = false)
	private String accountId;

	@Column(nullable = false)
	private long amount;

	@OneToMany(mappedBy = "account")
	private List<AccountTransaction> accountTransactions;

	public AccountEntity(String accountId, long amount) {
		this.accountId = accountId;
		this.amount = amount;
		accountTransactions=new ArrayList<>();
	}
	public static void validateAmount(long amount) {
		if (amount <= 0) {
			throw new InvalidAmountException(amount);
		}
	}

}
