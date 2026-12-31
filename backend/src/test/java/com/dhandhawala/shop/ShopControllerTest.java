package com.dhandhawala.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dhandhawala.product.CreateProductRequest;
import com.dhandhawala.product.ProductService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ShopControllerTest {

    @Test
    void storefrontShowsPriceAndAvailabilityWithoutStockCounts() {
        ShopService shopService = new ShopService();
        ProductService productService = new ProductService(shopService);
        ShopController controller = new ShopController(shopService, productService);
        Shop shop = shopService.createShop(new CreateShopRequest(
                "Sharma Kirana Store", "Ramesh Sharma", ShopType.KIRANA, "Gurugram", "sharma@upi"));
        productService.createProduct(shop.slug(),
                new CreateProductRequest("Atta 10kg", "ATTA10", 49900, 7, "Grocery"));
        productService.createProduct(shop.slug(),
                new CreateProductRequest("Rice 5kg", "RICE5", 34900, 0, "Grocery"));

        var response = controller.getStorefront(shop.slug());

        assertEquals(HttpStatus.OK, response.getStatusCode());
        var body = response.getBody();
        assertEquals("dhandhawala.vercel.app/shop/" + shop.slug(), body.shop().storefrontUrl());
        assertEquals(2, body.products().size());
        assertTrue(body.products().stream()
                .anyMatch(p -> p.sku().equals("ATTA10") && p.inStock() && p.pricePaise() == 49900));
        assertTrue(body.products().stream()
                .anyMatch(p -> p.sku().equals("RICE5") && !p.inStock()));
        assertFalse(body.toString().contains("sharma@upi"));
    }

    @Test
    void storefrontForUnknownShopIs404() {
        ShopService shopService = new ShopService();
        ShopController controller =
                new ShopController(shopService, new ProductService(shopService));

        assertEquals(HttpStatus.NOT_FOUND,
                controller.getStorefront("no-such-shop").getStatusCode());
    }
}
