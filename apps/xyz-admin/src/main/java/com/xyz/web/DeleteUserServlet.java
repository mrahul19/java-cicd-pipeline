package com.xyz.web;

import java.io.IOException;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.xyz.dataAccessObject.AdminDataAccessObject;

/** Deletes a user (POST only), then returns to the user list. */
@WebServlet(name = "DeleteUserServlet", urlPatterns = "/deleteUser")
public class DeleteUserServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private transient AdminDataAccessObject store;

    public DeleteUserServlet() {
    }

    DeleteUserServlet(AdminDataAccessObject store) {
        this.store = store;
    }

    @Override
    public void init() {
        if (store == null) {
            store = (AdminDataAccessObject) getServletContext().getAttribute(AppContextListener.DAO_ATTRIBUTE);
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String idText = request.getParameter("id");
        int id;
        try {
            id = Integer.parseInt(idText == null ? "" : idText.trim());
        } catch (NumberFormatException e) {
            Html.sendError(response, HttpServletResponse.SC_BAD_REQUEST, "User id must be a number.");
            return;
        }

        if (!store.delete(id)) {
            Html.sendError(response, HttpServletResponse.SC_NOT_FOUND, "No user with id " + id + ".");
            return;
        }
        response.sendRedirect(request.getContextPath() + "/viewUsers?deleted=" + id);
    }
}
