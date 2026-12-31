package com.dhandhawala.listing;

/**
 * Strategy for generating listing copy. The deterministic local
 * provider is always configured and answers today with no keys. An
 * external AI provider plugs in as another implementation with a
 * higher priority and isConfigured() gated on its env keys, so the
 * endpoint, permissions and UI stay unchanged when it arrives.
 */
public interface ListingSuggestionProvider {

    /** Stable provider name shown to the shopkeeper. */
    String name();

    /** False keeps the provider out of selection entirely. */
    boolean isConfigured();

    /** Higher wins; the local fallback sits at the bottom. */
    default int priority() {
        return 0;
    }

    SmartListingSuggestion suggest(SmartListingRequest request);
}
