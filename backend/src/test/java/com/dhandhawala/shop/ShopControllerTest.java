package com.dhandhawala.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ShopControllerTest {

    @Test
    void publicProfileNeverExposesUpiId() {
        ShopService shopService = new ShopService();
        ShopController controller = new ShopController(shopService);
        Shop shop = shopService.createShop(new CreateShopRequest(
                "Sharma Kirana Store", "Ramesh Sharma", ShopType.KIRANA, "Gurugram", "sharma@upi"));

        var response = controller.getShop(shop.slug());

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("dhandhawala.vercel.app/shop/" + shop.slug(),
                response.getBody().storefrontUrl());
        assertFalse(response.getBody().toString().contains("sharma@upi"));
    }

    @Test
    void unknownShopIs404() {
        ShopController controller = new ShopController(new ShopService());
        assertEquals(HttpStatus.NOT_FOUND,
                controller.getShop("no-such-shop").getStatusCode());
    }
}
