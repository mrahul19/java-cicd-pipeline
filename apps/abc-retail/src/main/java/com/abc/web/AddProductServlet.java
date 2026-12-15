package com.abc.web;

import java.io.IOException;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.abc.RetailModule;
import com.abc.dataAccessObject.RetailAccessObject;

/**
 * Adds a product from the form on addProduct.html.
 * On success it redirects to the new product's page (Post/Redirect/Get),
 * so refreshing the browser does not add the product twice.
 */
@WebServlet(name = "AddProductServlet", urlPatterns = "/addProduct")
public class AddProductServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    static final int MAX_NAME = 100;
    static final int MAX_DESCRIPTION = 500;
    static final int MAX_PRICE = 10_000_000;

    private transient RetailAccessObject store;

    public AddProductServlet() {
    }

    AddProductServlet(RetailAccessObject store) {
        this.store = store;
    }

    @Override
    public void init() {
        if (store == null) {
            store = (RetailAccessObject) getServletContext().getAttribute(AppContextListener.DAO_ATTRIBUTE);
        }
    }

    /** The form lives on a static page; a GET here just sends the browser there. */
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.sendRedirect(request.getContextPath() + "/addProduct.html");
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        request.setCharacterEncoding("UTF-8");
        String name = trim(request.getParameter("name"));
        String description = trim(request.getParameter("description"));
        String priceText = trim(request.getParameter("price"));

        if (name.isEmpty()) {
            Html.sendError(response, HttpServletResponse.SC_BAD_REQUEST, "Product name is required.");
            return;
        }
        if (name.length() > MAX_NAME) {
            Html.sendError(response, HttpServletResponse.SC_BAD_REQUEST,
                    "Product name must be at most " + MAX_NAME + " characters.");
            return;
        }
        if (description.length() > MAX_DESCRIPTION) {
            Html.sendError(response, HttpServletResponse.SC_BAD_REQUEST,
                    "Description must be at most " + MAX_DESCRIPTION + " characters.");
            return;
        }

        int price;
        try {
            price = Integer.parseInt(priceText);
        } catch (NumberFormatException e) {
            Html.sendError(response, HttpServletResponse.SC_BAD_REQUEST, "Price must be a whole number.");
            return;
        }
        if (price < 0 || price > MAX_PRICE) {
            Html.sendError(response, HttpServletResponse.SC_BAD_REQUEST,
                    "Price must be between 0 and " + MAX_PRICE + ".");
            return;
        }

        RetailModule product = store.add(name, description, price);
        response.sendRedirect(request.getContextPath() + "/displayProduct?id=" + product.getProduct_id() + "&added=1");
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
