package org.code.bank.exception;

public class SameAccountTransferException extends IllegalArgumentException {

	public SameAccountTransferException(String accountId) {
		super("Source and destination accounts must be different: " + accountId);
	}
}
