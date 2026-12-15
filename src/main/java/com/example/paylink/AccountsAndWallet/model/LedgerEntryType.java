package com.example.paylink.AccountsAndWallet.model;

/**
 * Immutable financial event types recorded in the wallet ledger.
 */
public enum LedgerEntryType {

    /** Credits available balance from an external card or agent cash deposit. */
    TOP_UP,

    /** Reserves funds by moving them from available balance to held balance. */
    HOLD,

    /** Releases a prior HOLD back to available balance when a payment fails before completion. */
    HOLD_RELEASE,

    /** Finalizes a prior HOLD on payment completion, reducing held balance. */
    FINAL_CHARGE,

    /** Credits available balance for a post-completion FR-27 refund without altering held funds. */
    REFUND,

    /** Credits service fee income to the PayLink platform revenue wallet. */
    FEE_CREDIT,

    /** Reverses previously credited fee income on the PayLink platform revenue wallet. */
    FEE_REVERSAL,

    /** Credits agent commission to the assisting agent's wallet upon payment completion. */
    COMMISSION_CREDIT,

    /** Debits previously credited agent commission on an FR-27 completed-payment refund. */
    COMMISSION_CLAWBACK
}
