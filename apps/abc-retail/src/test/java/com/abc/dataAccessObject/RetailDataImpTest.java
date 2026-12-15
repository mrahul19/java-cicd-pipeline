package com.abc.dataAccessObject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.abc.RetailModule;

class RetailDataImpTest {

    private RetailAccessObject store;

    @BeforeEach
    void setUp() {
        store = new RetailDataImp();
        store.create(new RetailModule(2001, "DemoName", "demo description", 280));
    }

    // The four checks from the original course sample, kept as regression tests.

    @Test
    void createProductShouldWorkSuccessfully() {
        assertNotNull(store.read(2001));
    }

    @Test
    void readNameShouldWorkSuccessfully() {
        assertEquals("DemoName", store.read(2001).getProduct_name());
    }

    @Test
    void readDescriptionShouldWorkSuccessfully() {
        assertEquals("demo description", store.read(2001).getProduct_description());
    }

    @Test
    void readPriceShouldWorkSuccessfully() {
        assertEquals(280, store.read(2001).getPrice());
    }

    // New behaviour.

    @Test
    void readMissingProductReturnsNull() {
        assertNull(store.read(9999));
    }

    @Test
    void createRejectsDuplicateId() {
        RetailModule duplicate = new RetailModule(2001, "Other", "", 1);
        assertThrows(IllegalArgumentException.class, () -> store.create(duplicate));
    }

    @Test
    void createRejectsNull() {
        assertThrows(IllegalArgumentException.class, () -> store.create(null));
    }

    @Test
    void addAssignsFirstIdToEmptyStore() {
        RetailAccessObject empty = new RetailDataImp();
        assertEquals(RetailDataImp.FIRST_ID, empty.add("A", "", 1).getProduct_id());
    }

    @Test
    void addAssignsNextIdAfterHighest() {
        RetailModule added = store.add("Jeans", "Slim fit", 2999);
        assertEquals(2002, added.getProduct_id());
        assertEquals("Jeans", store.read(2002).getProduct_name());
    }

    @Test
    void readAllReturnsProductsOrderedById() {
        store.create(new RetailModule(1500, "Earlier", "", 10));
        List<RetailModule> all = store.readAll();
        assertEquals(2, all.size());
        assertEquals(1500, all.get(0).getProduct_id());
        assertEquals(2001, all.get(1).getProduct_id());
    }

    @Test
    void concurrentAddsGetUniqueIds() throws InterruptedException {
        RetailAccessObject empty = new RetailDataImp();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        for (int i = 0; i < 200; i++) {
            pool.submit(() -> empty.add("p", "", 1));
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        assertEquals(200, empty.readAll().size());
    }
}
