package org.code.bank.usecase.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;

public record BalanceRequest(@NotBlank String accountId, @NotNull @Positive long amount,
							 @NotBlank String transactionId) {
}
