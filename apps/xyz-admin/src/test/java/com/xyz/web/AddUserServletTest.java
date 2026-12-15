package com.xyz.web;

import static com.xyz.web.ServletTestSupport.captureBody;
import static com.xyz.web.ServletTestSupport.request;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.io.StringWriter;
import java.util.Map;

import javax.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.xyz.AdminModule;
import com.xyz.dataAccessObject.AdminDataAccessObject;
import com.xyz.dataAccessObject.AdminDataImp;

class AddUserServletTest {

    private AdminDataAccessObject store;
    private AddUserServlet servlet;
    private HttpServletResponse response;

    @BeforeEach
    void setUp() {
        store = new AdminDataImp();
        servlet = new AddUserServlet(store);
        servlet.init();
        response = mock(HttpServletResponse.class);
    }

    @Test
    void validUserIsStoredAndRedirectsToItsPage() throws Exception {
        servlet.doPost(request(Map.of("name", " Asha Rao ", "email", "asha@example.com", "age", "29")), response);

        AdminModule saved = store.readAll().get(0);
        assertEquals("Asha Rao", saved.getUser_name());
        assertEquals("asha@example.com", saved.getUser_emailId());
        assertEquals(29, saved.getAge());
        verify(response).sendRedirect("/viewUsers?id=" + saved.getUser_id() + "&added=1");
    }

    @Test
    void missingNameIsRejected() throws Exception {
        assertRejected(Map.of("email", "a@example.com", "age", "20"), HttpServletResponse.SC_BAD_REQUEST, "Name");
    }

    @Test
    void invalidEmailIsRejected() throws Exception {
        assertRejected(Map.of("name", "A", "email", "not-an-email", "age", "20"),
                HttpServletResponse.SC_BAD_REQUEST, "valid email");
    }

    @Test
    void nonNumericAgeIsRejected() throws Exception {
        assertRejected(Map.of("name", "A", "email", "a@example.com", "age", "old"),
                HttpServletResponse.SC_BAD_REQUEST, "whole number");
    }

    @Test
    void ageOutOfRangeIsRejected() throws Exception {
        assertRejected(Map.of("name", "A", "email", "a@example.com", "age", "5"),
                HttpServletResponse.SC_BAD_REQUEST, "between");
    }

    @Test
    void duplicateEmailIsAConflict() throws Exception {
        store.add("First", "same@example.com", 30);
        StringWriter body = captureBody(response);

        servlet.doPost(request(Map.of("name", "Second", "email", "same@example.com", "age", "31")), response);

        verify(response).setStatus(HttpServletResponse.SC_CONFLICT);
        assertTrue(body.toString().contains("already exists"));
        assertEquals(1, store.readAll().size());
    }

    @Test
    void getRedirectsToForm() throws Exception {
        servlet.doGet(request(Map.of()), response);
        verify(response).sendRedirect("/addUser.html");
    }

    private void assertRejected(Map<String, String> params, int status, String expectedMessage) throws Exception {
        StringWriter body = captureBody(response);
        servlet.doPost(request(params), response);
        verify(response).setStatus(status);
        assertTrue(body.toString().contains(expectedMessage), body.toString());
        assertTrue(store.readAll().isEmpty());
    }
}
