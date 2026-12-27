package com.dhandhawala.product;

import jakarta.validation.constraints.NotNull;

/**
 * Stock change for one product: positive delta is a restock or purchase
 * received, negative delta is a sale or damage write-off. Zero is rejected
 * by the service because it would be a meaningless write.
 */
public record AdjustStockRequest(@NotNull Integer delta) {
}
