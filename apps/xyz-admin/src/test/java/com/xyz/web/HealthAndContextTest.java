package com.xyz.web;

import static com.xyz.web.ServletTestSupport.captureBody;
import static com.xyz.web.ServletTestSupport.request;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.StringWriter;
import java.util.Map;

import javax.servlet.ServletContext;
import javax.servlet.ServletContextEvent;
import javax.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.xyz.dataAccessObject.AdminDataAccessObject;

class HealthAndContextTest {

    @Test
    void healthReportsUp() throws Exception {
        HttpServletResponse response = mock(HttpServletResponse.class);
        StringWriter body = captureBody(response);

        new HealthServlet().doGet(request(Map.of()), response);

        verify(response).setStatus(HttpServletResponse.SC_OK);
        verify(response).setContentType("application/json;charset=UTF-8");
        assertTrue(body.toString().contains("\"status\":\"UP\""));
        assertTrue(body.toString().contains("\"service\":\"xyz-admin\""));
    }

    @Test
    void startupCreatesSeededStore() {
        ServletContext context = mock(ServletContext.class);
        ServletContextEvent event = mock(ServletContextEvent.class);
        when(event.getServletContext()).thenReturn(context);

        new AppContextListener().contextInitialized(event);

        ArgumentCaptor<Object> store = ArgumentCaptor.forClass(Object.class);
        verify(context).setAttribute(eq(AppContextListener.DAO_ATTRIBUTE), store.capture());
        assertEquals(3, ((AdminDataAccessObject) store.getValue()).readAll().size());
    }

    @Test
    void escapeHandlesNullAndSpecialCharacters() {
        assertEquals("", Html.escape(null));
        assertEquals("a&lt;b&gt;&amp;&quot;&#39;", Html.escape("a<b>&\"'"));
    }

    @Test
    void versionDefaultsToDev() {
        String expected = System.getenv("APP_VERSION") == null ? "dev" : System.getenv("APP_VERSION");
        assertEquals(expected, Html.version());
    }
}
