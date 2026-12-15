package com.abc.web;

import static com.abc.web.ServletTestSupport.captureBody;
import static com.abc.web.ServletTestSupport.request;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.io.StringWriter;
import java.util.Map;

import javax.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.abc.dataAccessObject.RetailAccessObject;
import com.abc.dataAccessObject.RetailDataImp;

class DisplayProductServletTest {

    private RetailAccessObject store;
    private DisplayProductServlet servlet;
    private HttpServletResponse response;
    private StringWriter body;

    @BeforeEach
    void setUp() throws Exception {
        store = new RetailDataImp();
        servlet = new DisplayProductServlet(store);
        servlet.init();
        response = mock(HttpServletResponse.class);
        body = captureBody(response);
    }

    @Test
    void listsAllProducts() throws Exception {
        AppContextListener.seed(store);
        servlet.doGet(request(Map.of()), response);
        verify(response).setStatus(HttpServletResponse.SC_OK);
        assertTrue(body.toString().contains("Denim jacket"));
        assertTrue(body.toString().contains("Cotton t-shirt"));
        assertTrue(body.toString().contains("3 products"));
    }

    @Test
    void emptyStoreShowsHint() throws Exception {
        servlet.doGet(request(Map.of()), response);
        assertTrue(body.toString().contains("No products yet"));
    }

    @Test
    void showsOneProductById() throws Exception {
        int id = store.add("Jeans", "Dark wash", 2999).getProduct_id();
        servlet.doGet(request(Map.of("id", String.valueOf(id), "added", "1")), response);
        verify(response).setStatus(HttpServletResponse.SC_OK);
        assertTrue(body.toString().contains("Dark wash"));
        assertTrue(body.toString().contains("Product added."));
    }

    @Test
    void unknownIdIs404() throws Exception {
        servlet.doGet(request(Map.of("id", "424242")), response);
        verify(response).setStatus(HttpServletResponse.SC_NOT_FOUND);
    }

    @Test
    void nonNumericIdIs400() throws Exception {
        servlet.doGet(request(Map.of("id", "abc")), response);
        verify(response).setStatus(HttpServletResponse.SC_BAD_REQUEST);
    }

    @Test
    void productTextIsHtmlEscaped() throws Exception {
        store.add("<script>alert('x')</script>", "\"quoted\" & more", 1);
        servlet.doGet(request(Map.of()), response);
        String html = body.toString();
        assertFalse(html.contains("<script>alert"));
        assertTrue(html.contains("&lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt;"));
        assertTrue(html.contains("&quot;quoted&quot; &amp; more"));
    }
}
