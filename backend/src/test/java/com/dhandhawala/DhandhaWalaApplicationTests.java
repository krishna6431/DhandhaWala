package com.dhandhawala;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Loads the full Spring context. This catches wiring mistakes that unit
 * tests miss, such as a service with two constructors where Spring does
 * not know which one to use.
 */
@SpringBootTest
class DhandhaWalaApplicationTests {

    @Test
    void contextLoads() {
    }
}
