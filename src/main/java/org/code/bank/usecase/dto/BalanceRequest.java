package org.code.bank.usecase.dto;

public record BalanceRequest(String accountId, long amount, String transactionId) {
}
