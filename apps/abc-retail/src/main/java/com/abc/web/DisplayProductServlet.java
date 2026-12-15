package com.abc.web;

import java.io.IOException;
import java.util.List;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.abc.RetailModule;
import com.abc.dataAccessObject.RetailAccessObject;

/**
 * Shows product details.
 *   /displayProduct        every product, as a table
 *   /displayProduct?id=N   one product
 */
@WebServlet(name = "DisplayProductServlet", urlPatterns = "/displayProduct")
public class DisplayProductServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private transient RetailAccessObject store;

    public DisplayProductServlet() {
    }

    DisplayProductServlet(RetailAccessObject store) {
        this.store = store;
    }

    @Override
    public void init() {
        if (store == null) {
            store = (RetailAccessObject) getServletContext().getAttribute(AppContextListener.DAO_ATTRIBUTE);
        }
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String idText = request.getParameter("id");
        if (idText == null || idText.isBlank()) {
            showAll(response);
            return;
        }

        int id;
        try {
            id = Integer.parseInt(idText.trim());
        } catch (NumberFormatException e) {
            Html.sendError(response, HttpServletResponse.SC_BAD_REQUEST, "Product id must be a number.");
            return;
        }

        RetailModule product = store.read(id);
        if (product == null) {
            Html.sendError(response, HttpServletResponse.SC_NOT_FOUND, "No product with id " + id + ".");
            return;
        }

        String notice = "1".equals(request.getParameter("added"))
                ? "<p class=\"notice\">Product added.</p>" : "";
        Html.send(response, HttpServletResponse.SC_OK, "Product " + id, notice
                + "<dl class=\"details\">"
                + "<dt>Id</dt><dd>" + product.getProduct_id() + "</dd>"
                + "<dt>Name</dt><dd>" + Html.escape(product.getProduct_name()) + "</dd>"
                + "<dt>Description</dt><dd>" + Html.escape(product.getProduct_description()) + "</dd>"
                + "<dt>Price</dt><dd>&#8377; " + product.getPrice() + "</dd>"
                + "</dl><p><a href=\"displayProduct\">All products</a></p>");
    }

    private void showAll(HttpServletResponse response) throws IOException {
        List<RetailModule> products = store.readAll();
        StringBuilder body = new StringBuilder();
        if (products.isEmpty()) {
            body.append("<p>No products yet. <a href=\"addProduct.html\">Add one</a>.</p>");
        } else {
            body.append("<p>").append(products.size()).append(" products</p>")
                .append("<table><thead><tr><th>Id</th><th>Name</th><th>Description</th><th>Price (&#8377;)</th></tr></thead><tbody>");
            for (RetailModule p : products) {
                body.append("<tr><td><a href=\"displayProduct?id=").append(p.getProduct_id()).append("\">")
                    .append(p.getProduct_id()).append("</a></td>")
                    .append("<td>").append(Html.escape(p.getProduct_name())).append("</td>")
                    .append("<td>").append(Html.escape(p.getProduct_description())).append("</td>")
                    .append("<td class=\"num\">").append(p.getPrice()).append("</td></tr>");
            }
            body.append("</tbody></table>");
        }
        Html.send(response, HttpServletResponse.SC_OK, "Products", body.toString());
    }
}
