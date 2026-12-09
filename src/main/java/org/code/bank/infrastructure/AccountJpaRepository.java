package org.code.bank.infrastructure;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.code.bank.entity.AccountEntity;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountJpaRepository extends JpaRepository<AccountEntity, Long> {

	Optional<AccountEntity> findByAccountId(String accountId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select account from AccountEntity account where account.accountId = :accountId")
	Optional<AccountEntity> findByAccountIdForUpdate(@Param("accountId") String accountId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update AccountEntity account set account.amount = account.amount + :amount where account.accountId = :accountId")
	void increaseBalance(@Param("accountId") String accountId, @Param("amount") long amount);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update AccountEntity account set account.amount = account.amount - :amount " +
			"where account.accountId = :accountId and account.amount >= :amount")
	int decreaseBalanceIfSufficient(@Param("accountId") String accountId, @Param("amount") long amount);

}
