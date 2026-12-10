package org.code.bank.infrastructure;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import org.code.bank.entity.transaction.Direction;


@Converter
public class DirectionConverter implements AttributeConverter<Direction, Integer> {

	private static final Map<Integer, Direction> DIRECTIONS = new ConcurrentHashMap<>();

	static {
		for (Direction direction : Direction.values()) {
			DIRECTIONS.put(direction.getCode(), direction);
		}
	}

	@Override
	public Integer convertToDatabaseColumn(Direction direction) {
		return direction == null ? null : direction.getCode();
	}

	@Override
	public Direction convertToEntityAttribute(Integer databaseValue) {
		if (databaseValue == null) {
			return null;
		}

		Direction direction = DIRECTIONS.get(databaseValue);

		if (direction == null) {
			throw new IllegalArgumentException(
					"Unknown direction code: " + databaseValue);
		}

		return direction;
	}
}