package com.recapplease.raffle;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** A wallet in the raffle. The email is only for telling a winner. */
@Entity
@Table(name = "raffle_entry")
class RaffleEntry {

    @Id
    @GeneratedValue
    private Long id;

    @Column(name = "wallet_id", nullable = false, unique = true, length = 12)
    private String walletId;

    @Column(nullable = false, length = 254)
    private String email;

    private LocalDateTime consentAt;

    private LocalDateTime createdAt;

    /** The demo account the wallet is linked to, from the token; null for guests. */
    private String accountId;

    private boolean simulated;

    protected RaffleEntry() {
    }

    RaffleEntry(String walletId, LocalDateTime now, boolean simulated) {
        this.walletId = walletId;
        this.createdAt = now;
        this.simulated = simulated;
    }

    void consent(String email, LocalDateTime now) {
        this.email = email;
        this.consentAt = now;
    }

    void link(String accountId) {
        this.accountId = accountId;
    }

    String getWalletId() { return walletId; }
    String getEmail() { return email; }
    String getAccountId() { return accountId; }
}
