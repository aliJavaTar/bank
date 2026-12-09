package org.code.bank.exception;

public class InsufficientBalanceException extends RuntimeException {

	public InsufficientBalanceException(String accountId, long amount) {
		super("Insufficient balance for account: " + accountId + ", amount: " + amount);
	}
}
