package com.abc.web;

import static com.abc.web.ServletTestSupport.captureBody;
import static com.abc.web.ServletTestSupport.request;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.io.StringWriter;
import java.util.Map;

import javax.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.abc.RetailModule;
import com.abc.dataAccessObject.RetailAccessObject;
import com.abc.dataAccessObject.RetailDataImp;

class AddProductServletTest {

    private RetailAccessObject store;
    private AddProductServlet servlet;
    private HttpServletResponse response;

    @BeforeEach
    void setUp() {
        store = new RetailDataImp();
        servlet = new AddProductServlet(store);
        servlet.init();
        response = mock(HttpServletResponse.class);
    }

    @Test
    void validProductIsStoredAndRedirectsToItsPage() throws Exception {
        servlet.doPost(request(Map.of("name", " Denim jacket ", "description", "Blue", "price", "4999")), response);

        RetailModule saved = store.readAll().get(0);
        assertEquals("Denim jacket", saved.getProduct_name());
        assertEquals("Blue", saved.getProduct_description());
        assertEquals(4999, saved.getPrice());
        verify(response).sendRedirect("/displayProduct?id=" + saved.getProduct_id() + "&added=1");
    }

    @Test
    void descriptionIsOptional() throws Exception {
        servlet.doPost(request(Map.of("name", "Socks", "price", "99")), response);
        assertEquals("", store.readAll().get(0).getProduct_description());
    }

    @Test
    void missingNameIsRejected() throws Exception {
        assertRejected(Map.of("price", "10"), "name is required");
    }

    @Test
    void tooLongNameIsRejected() throws Exception {
        assertRejected(Map.of("name", "x".repeat(AddProductServlet.MAX_NAME + 1), "price", "10"), "at most");
    }

    @Test
    void tooLongDescriptionIsRejected() throws Exception {
        assertRejected(Map.of("name", "A", "description", "x".repeat(AddProductServlet.MAX_DESCRIPTION + 1),
                "price", "10"), "Description");
    }

    @Test
    void nonNumericPriceIsRejected() throws Exception {
        assertRejected(Map.of("name", "A", "price", "ten"), "whole number");
    }

    @Test
    void negativePriceIsRejected() throws Exception {
        assertRejected(Map.of("name", "A", "price", "-1"), "between");
    }

    @Test
    void getRedirectsToForm() throws Exception {
        servlet.doGet(request(Map.of()), response);
        verify(response).sendRedirect("/addProduct.html");
    }

    private void assertRejected(Map<String, String> params, String expectedMessage) throws Exception {
        StringWriter body = captureBody(response);
        servlet.doPost(request(params), response);
        verify(response).setStatus(HttpServletResponse.SC_BAD_REQUEST);
        assertTrue(body.toString().contains(expectedMessage), body.toString());
        assertTrue(store.readAll().isEmpty());
    }
}
