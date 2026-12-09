package org.code.bank.entity.transaction;

import lombok.Getter;

@Getter
public enum TransactionType {
	CREDIT(1),
	DEBIT(2),
	TRANSFER(3);

	private final int code;

	TransactionType(int code) {
		this.code = code;
	}

}
