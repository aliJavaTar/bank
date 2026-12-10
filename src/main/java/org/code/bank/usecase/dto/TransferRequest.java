package org.code.bank.usecase.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record TransferRequest(@NotBlank String sourceAccountId, @NotBlank String destinationAccountId,
							  @Positive long amount,
							  @NotBlank @Size(max = 100) String transactionId) {
}
