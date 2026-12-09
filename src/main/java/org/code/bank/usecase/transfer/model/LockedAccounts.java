package org.code.bank.usecase.transfer.model;

import org.code.bank.entity.AccountEntity;

public record LockedAccounts(AccountEntity source, AccountEntity destination) {
}
