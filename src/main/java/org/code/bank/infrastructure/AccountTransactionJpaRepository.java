package org.code.bank.infrastructure;

import org.code.bank.entity.AccountTransaction;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountTransactionJpaRepository extends JpaRepository<AccountTransaction, Long> {



}
