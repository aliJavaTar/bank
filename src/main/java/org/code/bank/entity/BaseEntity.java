package org.code.bank.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;

import lombok.Getter;

@MappedSuperclass
@Getter
public abstract class BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE)
	@Column(nullable = false, updatable = false)
	private Long id;

	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	@PrePersist
	protected void setCreatedAt() {
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}
}
