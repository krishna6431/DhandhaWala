package com.dhandhawala.listing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dhandhawala.shop.CreateShopRequest;
import com.dhandhawala.shop.ShopService;
import com.dhandhawala.shop.ShopType;
import java.util.List;
import org.junit.jupiter.api.Test;

class LocalSmartListingProviderTest {

    private final LocalSmartListingProvider provider =
            new LocalSmartListingProvider();

    @Test
    void attaGetsGroceryCategoryAndPackSizeFromName() {
        SmartListingSuggestion suggestion = provider.suggest(
                new SmartListingRequest("Atta 10kg", 49900L, null, null));

        assertEquals("Grocery and Staples", suggestion.category());
        assertEquals("10 kg", suggestion.unitLabel());
        assertTrue(suggestion.description().contains("Atta 10kg"));
        assertTrue(suggestion.offerText().contains("₹499"));
        assertEquals("local-smart", suggestion.provider());
        assertTrue(suggestion.tags().contains("atta"));
    }

    @Test
    void shopkeeperCategoryAndUnitWinOverRules() {
        SmartListingSuggestion suggestion = provider.suggest(
                new SmartListingRequest("Toned Milk", 2700L, "500 ml", "Fresh"));

        assertEquals("Fresh", suggestion.category());
        assertEquals("500 ml", suggestion.unitLabel());
    }

    @Test
    void unknownProductStillGetsEditableCopy() {
        SmartListingSuggestion suggestion = provider.suggest(
                new SmartListingRequest("Wooden Spoon", null, null, null));

        assertEquals("General Store", suggestion.category());
        assertEquals("1 pc", suggestion.unitLabel());
        assertTrue(suggestion.description().contains("Wooden Spoon"));
    }

    @Test
    void failingProviderFallsBackToLocalGenerator() {
        ShopService shopService = new ShopService();
        shopService.createShop(new CreateShopRequest(
                "Sharma Kirana Store", "Ramesh Sharma",
                ShopType.KIRANA, "Gurugram", null));
        ListingSuggestionProvider broken = new ListingSuggestionProvider() {
            @Override
            public String name() {
                return "external-ai";
            }

            @Override
            public boolean isConfigured() {
                return true;
            }

            @Override
            public int priority() {
                return 10;
            }

            @Override
            public SmartListingSuggestion suggest(SmartListingRequest request) {
                throw new IllegalStateException("provider down");
            }
        };
        SmartListingService service = new SmartListingService(
                shopService, List.of(broken, provider));

        SmartListingSuggestion suggestion = service.suggest(
                "sharma-kirana-store",
                new SmartListingRequest("Rice 5kg", 39900L, null, null));

        assertEquals("local-smart", suggestion.provider());
        assertEquals("5 kg", suggestion.unitLabel());
    }
}
