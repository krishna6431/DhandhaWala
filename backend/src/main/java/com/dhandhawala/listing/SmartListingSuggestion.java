package com.dhandhawala.listing;

import java.util.List;

/**
 * Editable listing copy for the store page. Nothing here is saved by
 * the suggestion call itself: the shopkeeper reviews and edits every
 * field, then saves through the normal product APIs. provider names
 * which generator produced it, so the UI never claims an external
 * AI model answered when the local generator did.
 */
public record SmartListingSuggestion(
        String description,
        String category,
        String unitLabel,
        List<String> tags,
        String offerText,
        String provider) {
}
