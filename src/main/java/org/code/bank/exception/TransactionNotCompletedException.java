package org.code.bank.exception;

public class TransactionNotCompletedException extends RuntimeException {

	public TransactionNotCompletedException(String transactionId) {
		super("Transaction is not completed: " + transactionId);
	}
}
