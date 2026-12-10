package org.code.bank.usecase.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record BalanceRequest(@NotBlank String accountId, @Positive long amount,
							 @NotBlank @Size(max = 100) String transactionId) {
}
