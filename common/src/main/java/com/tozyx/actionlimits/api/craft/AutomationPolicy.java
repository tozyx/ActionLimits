package com.tozyx.actionlimits.api.craft;

/** How an individual rule handles crafts without a player. */
public enum AutomationPolicy {
    /** Block the matching automated craft regardless of any player's remaining allowance. */
    DENY,
    /** Skip this rule for automation. Other matching rules can still deny the craft. */
    IGNORE
}
