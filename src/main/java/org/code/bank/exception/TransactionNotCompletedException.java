package org.code.bank.exception;

import org.code.bank.entity.transaction.Status;

public class TransactionNotCompletedException extends RuntimeException {

	public TransactionNotCompletedException(String transactionId, Status status) {
		super("Transaction '%s' cannot be replayed because its status is %s.".formatted(transactionId, status));
	}
}
