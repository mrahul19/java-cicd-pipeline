package com.abc.dataAccessObject;

import java.util.List;

import com.abc.RetailModule;

/** Storage for products. */
public interface RetailAccessObject {

    /** Stores a product under its own id. Fails if that id is already taken. */
    void create(RetailModule product);

    /** Stores a new product under the next free id and returns it. */
    RetailModule add(String name, String description, int price);

    /** Returns the product with this id, or null. */
    RetailModule read(int product_id);

    /** Returns every product, ordered by id. */
    List<RetailModule> readAll();
}
