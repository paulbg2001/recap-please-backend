package com.recapplease.priority;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import java.time.LocalDateTime;

/** One per account, usable once. */
@Entity
class PriorityCode {

    static final int LENGTH = 10;

    @Id
    @GeneratedValue
    private Long id;

    @Column(nullable = false, unique = true)
    private String account;
    @Column(nullable = false, unique = true, length = LENGTH)
    private String code;
    @Column(nullable = false)
    private LocalDateTime createdAt;
    /** Null until a ticket was bought with it. */
    private LocalDateTime usedAt;

    protected PriorityCode() {
    }

    PriorityCode(String account, String code, LocalDateTime createdAt) {
        this.account = account;
        this.code = code;
        this.createdAt = createdAt;
    }

    String getCode() { return code; }
    LocalDateTime getUsedAt() { return usedAt; }
}
