package com.recapplease.account;

import java.util.List;

/** A made-up festival account (N6). nights: the festival nights, from 1, when its ticket was scanned at the gate. */
public record DemoAccount(String id, String name, Ticket ticket, List<Integer> nights) {

    enum Ticket {
        GA, VIP
    }

    public boolean wasScannedOn(int night) {
        return nights.contains(night);
    }
}
