package com.abc.dataAccessObject;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import com.abc.RetailModule;

/**
 * In-memory product store. Thread-safe, because Tomcat serves requests on many threads.
 * Data lives as long as the container: this phase of the brief has no database.
 */
public class RetailDataImp implements RetailAccessObject {

    static final int FIRST_ID = 1001;

    private final TreeMap<Integer, RetailModule> products = new TreeMap<>();

    @Override
    public synchronized void create(RetailModule product) {
        if (product == null) {
            throw new IllegalArgumentException("product must not be null");
        }
        if (products.containsKey(product.getProduct_id())) {
            throw new IllegalArgumentException("product id " + product.getProduct_id() + " already exists");
        }
        products.put(product.getProduct_id(), product);
    }

    @Override
    public synchronized RetailModule add(String name, String description, int price) {
        int nextId = products.isEmpty() ? FIRST_ID : products.lastKey() + 1;
        RetailModule product = new RetailModule(nextId, name, description, price);
        products.put(nextId, product);
        return product;
    }

    @Override
    public synchronized RetailModule read(int product_id) {
        return products.get(product_id);
    }

    @Override
    public synchronized List<RetailModule> readAll() {
        return new ArrayList<>(products.values());
    }
}
