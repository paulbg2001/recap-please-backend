package com.recapplease.checkin;

/** tokens: earned now, 0 unless OK. distanceMeters: only for TOO_FAR. */
record CheckinResult(CheckinStatus status, int tokens, Integer distanceMeters, WalletView wallet) {
}
