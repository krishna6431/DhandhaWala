package com.dhandhawala.listing;

import com.dhandhawala.shop.ShopNotFoundException;
import com.dhandhawala.shop.ShopService;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Picks the best configured listing provider and never lets a
 * provider failure break product creation: if a higher-priority
 * provider throws, the next configured one answers, and the local
 * generator is always there as the last resort.
 */
@Service
public class SmartListingService {

    private final ShopService shopService;
    private final List<ListingSuggestionProvider> providers;

    public SmartListingService(ShopService shopService,
                               List<ListingSuggestionProvider> providers) {
        this.shopService = shopService;
        this.providers = providers.stream()
                .sorted(Comparator.comparingInt(
                        ListingSuggestionProvider::priority).reversed())
                .toList();
    }

    public SmartListingSuggestion suggest(String shopSlug,
                                          SmartListingRequest request) {
        if (shopService.findBySlug(shopSlug).isEmpty()) {
            throw new ShopNotFoundException(shopSlug);
        }
        RuntimeException lastFailure = null;
        for (ListingSuggestionProvider provider : providers) {
            if (!provider.isConfigured()) {
                continue;
            }
            try {
                return provider.suggest(request);
            } catch (RuntimeException failure) {
                lastFailure = failure;
            }
        }
        throw lastFailure != null ? lastFailure
                : new IllegalStateException("No listing provider is configured");
    }
}
