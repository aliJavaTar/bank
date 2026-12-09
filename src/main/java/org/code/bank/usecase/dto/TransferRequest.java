package org.code.bank.usecase.dto;

public record TransferRequest(String sourceAccountId, String destinationAccountId, long amount, String transactionId) {
}
