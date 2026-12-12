package com.recapplease.account;

import com.recapplease.account.DemoAccount.Ticket;
import java.util.List;
import java.util.Optional;

/** The simulated Beach, Please! accounts: fixed, with no connection to the festival's own system. */
public final class DemoAccounts {

    static final List<DemoAccount> ALL = List.of(
            new DemoAccount("demo-alex", "Alex", Ticket.GA, List.of(1, 2, 3)),
            new DemoAccount("demo-maria", "Maria", Ticket.VIP, List.of(1, 2, 3, 4, 5)));

    private DemoAccounts() {
    }

    public static Optional<DemoAccount> find(String id) {
        return ALL.stream().filter(account -> account.id().equals(id)).findFirst();
    }
}
