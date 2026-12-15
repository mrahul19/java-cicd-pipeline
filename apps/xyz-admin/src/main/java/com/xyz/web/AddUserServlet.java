package com.xyz.web;

import java.io.IOException;
import java.util.regex.Pattern;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.xyz.AdminModule;
import com.xyz.dataAccessObject.AdminDataAccessObject;

/**
 * Adds a user from the form on addUser.html, then redirects to the new user's page
 * (Post/Redirect/Get, so a browser refresh does not add the user twice).
 */
@WebServlet(name = "AddUserServlet", urlPatterns = "/addUser")
public class AddUserServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    static final int MAX_NAME = 100;
    static final int MAX_EMAIL = 254;
    static final int MIN_AGE = 13;
    static final int MAX_AGE = 120;

    /** Deliberately simple: something@something.tld, no spaces. */
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private transient AdminDataAccessObject store;

    public AddUserServlet() {
    }

    AddUserServlet(AdminDataAccessObject store) {
        this.store = store;
    }

    @Override
    public void init() {
        if (store == null) {
            store = (AdminDataAccessObject) getServletContext().getAttribute(AppContextListener.DAO_ATTRIBUTE);
        }
    }

    /** The form lives on a static page; a GET here just sends the browser there. */
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.sendRedirect(request.getContextPath() + "/addUser.html");
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        request.setCharacterEncoding("UTF-8");
        String name = trim(request.getParameter("name"));
        String email = trim(request.getParameter("email"));
        String ageText = trim(request.getParameter("age"));

        if (name.isEmpty() || name.length() > MAX_NAME) {
            Html.sendError(response, HttpServletResponse.SC_BAD_REQUEST,
                    "Name is required and must be at most " + MAX_NAME + " characters.");
            return;
        }
        if (email.length() > MAX_EMAIL || !EMAIL.matcher(email).matches()) {
            Html.sendError(response, HttpServletResponse.SC_BAD_REQUEST, "Enter a valid email address.");
            return;
        }

        int age;
        try {
            age = Integer.parseInt(ageText);
        } catch (NumberFormatException e) {
            Html.sendError(response, HttpServletResponse.SC_BAD_REQUEST, "Age must be a whole number.");
            return;
        }
        if (age < MIN_AGE || age > MAX_AGE) {
            Html.sendError(response, HttpServletResponse.SC_BAD_REQUEST,
                    "Age must be between " + MIN_AGE + " and " + MAX_AGE + ".");
            return;
        }

        AdminModule user;
        try {
            user = store.add(name, email, age);
        } catch (IllegalArgumentException duplicate) {
            Html.sendError(response, HttpServletResponse.SC_CONFLICT, duplicate.getMessage() + ".");
            return;
        }
        response.sendRedirect(request.getContextPath() + "/viewUsers?id=" + user.getUser_id() + "&added=1");
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
