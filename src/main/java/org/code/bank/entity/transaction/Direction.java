package org.code.bank.entity.transaction;

import lombok.Getter;

@Getter
public enum Direction {
    CREDIT(1),
    DEBIT(2);

    private final int code;

    Direction(int code) {
        this.code = code;
    }
}