package org.code.bank.exception;

public class InvalidAmountException extends IllegalArgumentException {

	public InvalidAmountException(long amount) {
		super("Amount must not be negative: " + amount);
	}
}
