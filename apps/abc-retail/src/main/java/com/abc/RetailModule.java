package com.abc;

/**
 * A product in the ABC retail catalogue.
 * Field names follow the original course sample (product_id, product_name, ...).
 */
public class RetailModule {

    private int product_id;
    private String product_name;
    private String product_description;
    private int price;

    public RetailModule() {
    }

    public RetailModule(int productId, String productName, String productDescription, int price) {
        this.product_id = productId;
        this.product_name = productName;
        this.product_description = productDescription;
        this.price = price;
    }

    public int getProduct_id() {
        return product_id;
    }

    public void setProduct_id(int product_id) {
        this.product_id = product_id;
    }

    public String getProduct_name() {
        return product_name;
    }

    public void setProduct_name(String product_name) {
        this.product_name = product_name;
    }

    public String getProduct_description() {
        return product_description;
    }

    public void setProduct_description(String product_description) {
        this.product_description = product_description;
    }

    public int getPrice() {
        return price;
    }

    public void setPrice(int price) {
        this.price = price;
    }
}
