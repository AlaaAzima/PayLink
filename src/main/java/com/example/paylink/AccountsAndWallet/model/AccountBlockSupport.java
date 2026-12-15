package com.example.paylink.AccountsAndWallet.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Package-private policy helper evaluating permanent and temporary account blocks consistently
 * for {@link Customer} and {@link Agent}.
 */
final class AccountBlockSupport {

    private AccountBlockSupport() {
    }

    static boolean isBlocked(AccountStatus status, Instant blockedUntil, Instant now) {
        Objects.requireNonNull(now, "Current timestamp must not be null");
        if (status != AccountStatus.BLOCKED) {
            return false;
        }
        if (blockedUntil == null) {
            return true;
        }
        return !now.isAfter(blockedUntil);
    }

    static boolean isTemporaryBlockExpired(
            AccountStatus status, Instant blockedUntil, Instant now) {
        Objects.requireNonNull(now, "Current timestamp must not be null");
        return status == AccountStatus.BLOCKED
                && blockedUntil != null
                && now.isAfter(blockedUntil);
    }
}
