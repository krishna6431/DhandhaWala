package com.dukaanos.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.dukaanos.shop.CreateShopRequest;
import com.dukaanos.shop.ShopNotFoundException;
import com.dukaanos.shop.ShopService;
import com.dukaanos.shop.ShopType;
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
    void rejectsProductForUnknownShop() {
        assertThrows(ShopNotFoundException.class, () -> productService.createProduct(
                "no-such-shop",
                new CreateProductRequest("Atta 10kg", "ATTA-10", 54900, 25, "Grocery")));
    }
}
