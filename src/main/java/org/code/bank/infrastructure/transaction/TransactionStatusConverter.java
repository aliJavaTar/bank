package org.code.bank.infrastructure.transaction;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.code.bank.entity.transaction.Status;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class TransactionStatusConverter implements AttributeConverter<Status, Integer> {

	private static final Map<Integer, Status> STATUSES = new ConcurrentHashMap<>();

	static {
		for (Status type : Status.values()) {
			STATUSES.put(type.getCode(), type);
		}
	}

	@Override
	public Integer convertToDatabaseColumn(Status type) {
		return type == null ? null : type.getCode();
	}

	@Override
	public Status convertToEntityAttribute(Integer databaseValue) {
		if (databaseValue == null) {
			return null;
		}

		Status type = STATUSES.get(databaseValue);
		if (type == null) {
			throw new IllegalArgumentException("Unknown transaction status code: " + databaseValue);
		}
		return type;
	}
}
