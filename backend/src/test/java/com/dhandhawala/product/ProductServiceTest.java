package com.dhandhawala.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.dhandhawala.shop.CreateShopRequest;
import com.dhandhawala.shop.ShopNotFoundException;
import com.dhandhawala.shop.ShopService;
import com.dhandhawala.shop.ShopType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProductServiceTest {

    private ShopService shopService;
    private ProductService productService;

    @BeforeEach
    void setUp() {
        shopService = new ShopService();
        productService = new ProductService(shopService);
        shopService.createShop(new CreateShopRequest(
                "Sharma Kirana Store", "Ramesh Sharma", ShopType.KIRANA, "Gurugram", null));
    }

    @Test
    void createsProductWithPriceInPaiseAndNormalizedSku() {
        Product product = productService.createProduct("sharma-kirana-store",
                new CreateProductRequest("Atta 10kg", " atta-10 ", 54900, 25, "Grocery"));

        assertEquals("ATTA-10", product.sku());
        assertEquals(54900, product.pricePaise());
        assertEquals(1, productService.listProducts("sharma-kirana-store").size());
    }

    @Test
    void rejectsDuplicateSkuInSameShop() {
        CreateProductRequest request =
                new CreateProductRequest("Atta 10kg", "ATTA-10", 54900, 25, "Grocery");
        productService.createProduct("sharma-kirana-store", request);

        assertThrows(DuplicateSkuException.class,
                () -> productService.createProduct("sharma-kirana-store", request));
    }

    @Test
    void allowsSameSkuInDifferentShops() {
        shopService.createShop(new CreateShopRequest(
                "Priya Boutique", "Priya", ShopType.INSTAGRAM_SELLER, "Delhi", null));
        CreateProductRequest request =
                new CreateProductRequest("Cotton Kurti", "KURTI-01", 99900, 10, "Clothing");

        productService.createProduct("sharma-kirana-store", request);
        productService.createProduct("priya-boutique", request);

        assertEquals(1, productService.listProducts("priya-boutique").size());
    }

    @Test
    void adjustsStockForRestockAndSale() {
        productService.createProduct("sharma-kirana-store",
                new CreateProductRequest("Atta 10kg", "ATTA-10", 54900, 25, "Grocery"));

        assertEquals(30, productService.adjustStock("sharma-kirana-store", "atta-10", 5).stockQuantity());
        assertEquals(28, productService.adjustStock("sharma-kirana-store", "ATTA-10", -2).stockQuantity());
    }

    @Test
    void rejectsSaleBeyondAvailableStock() {
        productService.createProduct("sharma-kirana-store",
                new CreateProductRequest("Atta 10kg", "ATTA-10", 54900, 1, "Grocery"));

        assertThrows(InsufficientStockException.class,
                () -> productService.adjustStock("sharma-kirana-store", "ATTA-10", -2));
        assertEquals(1, productService.listProducts("sharma-kirana-store").get(0).stockQuantity());
    }

    @Test
    void listsLowStockProductsFirst() {
        productService.createProduct("sharma-kirana-store",
                new CreateProductRequest("Atta 10kg", "ATTA-10", 54900, 25, "Grocery"));
        productService.createProduct("sharma-kirana-store",
                new CreateProductRequest("Rice 5kg", "RICE-5", 39900, 3, "Grocery"));
        productService.createProduct("sharma-kirana-store",
                new CreateProductRequest("Sugar 1kg", "SUGAR-1", 4500, 0, "Grocery"));

        var lowStock = productService.listLowStockProducts("sharma-kirana-store", 5);

        assertEquals(2, lowStock.size());
        assertEquals("SUGAR-1", lowStock.get(0).sku());
        assertEquals("RICE-5", lowStock.get(1).sku());
    }

    @Test
    void rejectsProductForUnknownShop() {
        assertThrows(ShopNotFoundException.class, () -> productService.createProduct(
                "no-such-shop",
                new CreateProductRequest("Atta 10kg", "ATTA-10", 54900, 25, "Grocery")));
    }

    @Test
    void storefrontDetailsCarryOfferAndRejectFakeOffers() {
        Product product = productService.createProduct("sharma-kirana-store",
                new CreateProductRequest("Atta 10kg", "ATTA-10", 49900, 25, "Grocery",
                        "Chakki fresh", "10 kg", "https://example.com/atta.png", 54900L));
        assertEquals(9, product.discountPercent());

        Product updated = productService.updateDetails("sharma-kirana-store", "ATTA-10",
                new UpdateProductDetailsRequest("Grocery", "Stone ground", "10 kg",
                        "https://example.com/atta2.png", 59900L));
        assertEquals(17, updated.discountPercent());
        assertEquals(25, updated.stockQuantity());

        assertThrows(IllegalArgumentException.class, () ->
                productService.updateDetails("sharma-kirana-store", "ATTA-10",
                        new UpdateProductDetailsRequest("Grocery", null, null,
                                "javascript:alert(1)", 40000L)));
    }
}
