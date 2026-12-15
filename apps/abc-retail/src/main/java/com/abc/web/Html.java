package com.abc.web;

import java.io.IOException;

import javax.servlet.http.HttpServletResponse;

/** Small helpers for server-rendered pages. */
final class Html {

    static final String SERVICE = "abc-retail";

    private Html() {
    }

    /** Escapes text for safe use inside HTML, so user input cannot inject markup or scripts. */
    static String escape(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            switch (c) {
                case '<': out.append("&lt;"); break;
                case '>': out.append("&gt;"); break;
                case '&': out.append("&amp;"); break;
                case '"': out.append("&quot;"); break;
                case '\'': out.append("&#39;"); break;
                default: out.append(c);
            }
        }
        return out.toString();
    }

    /** The build version, injected by the pipeline as APP_VERSION (image tag). */
    static String version() {
        String version = System.getenv("APP_VERSION");
        return version == null || version.isBlank() ? "dev" : version;
    }

    /** Wraps body HTML in the shared page layout. */
    static String page(String title, String body) {
        return "<!DOCTYPE html>\n"
                + "<html lang=\"en\"><head><meta charset=\"UTF-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<title>" + escape(title) + " | ABC Technologies</title>"
                + "<link rel=\"stylesheet\" href=\"css/style.css\"></head><body>"
                + "<header><a class=\"brand\" href=\"./\">ABC Technologies</a>"
                + "<nav><a href=\"addProduct.html\">Add product</a><a href=\"displayProduct\">View products</a></nav></header>"
                + "<main><h1>" + escape(title) + "</h1>" + body + "</main>"
                + "<footer>Retail module &middot; version " + escape(version()) + "</footer>"
                + "</body></html>";
    }

    /** Writes an HTML page with the given status code. */
    static void send(HttpServletResponse response, int status, String title, String body) throws IOException {
        response.setStatus(status);
        response.setContentType("text/html;charset=UTF-8");
        response.getWriter().write(page(title, body));
    }

    /** Writes an error page with a link back to the form. */
    static void sendError(HttpServletResponse response, int status, String message) throws IOException {
        send(response, status, "Something went wrong",
                "<p class=\"error\">" + escape(message) + "</p><p><a href=\"addProduct.html\">Back to the form</a></p>");
    }
}
