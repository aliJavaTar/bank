package org.code.bank.usecase.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

public record TransferRequest(@NotBlank String sourceAccountId, @NotBlank String destinationAccountId,
							  @NotNull long amount,
							  @NotBlank String transactionId) {
}
