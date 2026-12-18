package com.example.paylink.fraud.provider;

/**
 * Port providing velocity-window attempt counts and temporary block state for an account.
 *
 * <p>Integration contract for Payment Processing:
 * <ul>
 *   <li>{@link #getPaymentCountInLastMinute(String)} must return the number of <em>prior</em>
 *       initiated payment attempts within the configured sliding window, excluding the current
 *       in-flight payment attempt so {@link com.example.paylink.fraud.chain.VelocityLimitHandler}
 *       does not count the current attempt twice.</li>
 *   <li>Payment Processing must persist all initiated payment attempts (including rejected ones)
 *       so subsequent velocity checks reflect them per requirement Q9.</li>
 * </ul>
 */
public interface VelocityPaymentProvider {

    int getPaymentCountInLastMinute(String accountId);

    boolean isTemporarilyBlocked(String accountId);

    void blockAccountForTenMinutes(String accountId);
}
