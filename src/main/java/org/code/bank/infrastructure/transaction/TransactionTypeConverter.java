package org.code.bank.infrastructure.transaction;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.code.bank.entity.transaction.TransactionType;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class TransactionTypeConverter implements AttributeConverter<TransactionType, Integer> {

	private static final Map<Integer, TransactionType> TYPES = new ConcurrentHashMap<>();

	static {
		for (TransactionType type : TransactionType.values()) {
			TYPES.put(type.getCode(), type);
		}
	}

	@Override
	public Integer convertToDatabaseColumn(TransactionType type) {
		return type == null ? null : type.getCode();
	}

	@Override
	public TransactionType convertToEntityAttribute(Integer databaseValue) {
		if (databaseValue == null) {
			return null;
		}

		TransactionType type = TYPES.get(databaseValue);
		if (type == null) {
			throw new IllegalArgumentException("Unknown transaction type code: " + databaseValue);
		}
		return type;
	}
}
