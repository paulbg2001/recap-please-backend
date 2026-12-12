package com.recapplease.checkin;

/** What a wallet needs to know of the raffle. The raffle answers it, so this package doesn't depend on it. */
public interface RaffleStatus {

    boolean entered(String walletId);
}
