package com.abc.web;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/** Builds mock requests and captures what a servlet writes. */
final class ServletTestSupport {

    private ServletTestSupport() {
    }

    static HttpServletRequest request(Map<String, String> params) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getContextPath()).thenReturn("");
        params.forEach((key, value) -> when(request.getParameter(key)).thenReturn(value));
        return request;
    }

    /** A mock response whose body is written into the returned StringWriter. */
    static StringWriter captureBody(HttpServletResponse response) throws IOException {
        StringWriter body = new StringWriter();
        when(response.getWriter()).thenReturn(new PrintWriter(body));
        return body;
    }
}
