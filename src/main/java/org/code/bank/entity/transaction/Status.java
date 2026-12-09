package org.code.bank.entity.transaction;


import java.util.List;

import lombok.Getter;

@Getter
public enum Status {
	IN_PROGRESS(1),
	COMPLETED(2),
	FAILED(3);

	private final int code;

	Status(int code) {
		this.code = code;
	}

	public static List<Status> incompleteStatuses() {
		return List.of(IN_PROGRESS, FAILED);
	}

}
