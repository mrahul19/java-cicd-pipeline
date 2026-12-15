package com.xyz.web;

import java.io.IOException;
import java.util.List;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.xyz.AdminModule;
import com.xyz.dataAccessObject.AdminDataAccessObject;

/**
 * Shows users, each with a delete button.
 *   /viewUsers        every user, as a table
 *   /viewUsers?id=N   one user
 */
@WebServlet(name = "ViewUsersServlet", urlPatterns = "/viewUsers")
public class ViewUsersServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private transient AdminDataAccessObject store;

    public ViewUsersServlet() {
    }

    ViewUsersServlet(AdminDataAccessObject store) {
        this.store = store;
    }

    @Override
    public void init() {
        if (store == null) {
            store = (AdminDataAccessObject) getServletContext().getAttribute(AppContextListener.DAO_ATTRIBUTE);
        }
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String idText = request.getParameter("id");
        if (idText == null || idText.isBlank()) {
            showAll(request, response);
            return;
        }

        int id;
        try {
            id = Integer.parseInt(idText.trim());
        } catch (NumberFormatException e) {
            Html.sendError(response, HttpServletResponse.SC_BAD_REQUEST, "User id must be a number.");
            return;
        }

        AdminModule user = store.read(id);
        if (user == null) {
            Html.sendError(response, HttpServletResponse.SC_NOT_FOUND, "No user with id " + id + ".");
            return;
        }

        String notice = "1".equals(request.getParameter("added"))
                ? "<p class=\"notice\">User added.</p>" : "";
        Html.send(response, HttpServletResponse.SC_OK, user.getUser_name(), notice
                + "<dl class=\"details\">"
                + "<dt>Id</dt><dd>" + user.getUser_id() + "</dd>"
                + "<dt>Name</dt><dd>" + Html.escape(user.getUser_name()) + "</dd>"
                + "<dt>Email</dt><dd>" + Html.escape(user.getUser_emailId()) + "</dd>"
                + "<dt>Age</dt><dd>" + user.getAge() + "</dd>"
                + "</dl>" + deleteButton(user.getUser_id())
                + "<p><a href=\"viewUsers\">All users</a></p>");
    }

    private void showAll(HttpServletRequest request, HttpServletResponse response) throws IOException {
        StringBuilder body = new StringBuilder();
        String deleted = request.getParameter("deleted");
        if (deleted != null && deleted.matches("\\d{1,9}")) {
            body.append("<p class=\"notice\">User ").append(deleted).append(" deleted.</p>");
        }

        List<AdminModule> users = store.readAll();
        if (users.isEmpty()) {
            body.append("<p>No users yet. <a href=\"addUser.html\">Add one</a>.</p>");
        } else {
            body.append("<p>").append(users.size()).append(" users</p>")
                .append("<table><thead><tr><th>Id</th><th>Name</th><th>Email</th><th>Age</th><th></th></tr></thead><tbody>");
            for (AdminModule u : users) {
                body.append("<tr><td><a href=\"viewUsers?id=").append(u.getUser_id()).append("\">")
                    .append(u.getUser_id()).append("</a></td>")
                    .append("<td>").append(Html.escape(u.getUser_name())).append("</td>")
                    .append("<td>").append(Html.escape(u.getUser_emailId())).append("</td>")
                    .append("<td class=\"num\">").append(u.getAge()).append("</td>")
                    .append("<td>").append(deleteButton(u.getUser_id())).append("</td></tr>");
            }
            body.append("</tbody></table>");
        }
        Html.send(response, HttpServletResponse.SC_OK, "Users", body.toString());
    }

    /** Deletes go through a POST form, never a plain link, so crawlers and prefetching cannot delete users. */
    private static String deleteButton(int id) {
        return "<form class=\"inline\" method=\"post\" action=\"deleteUser\" "
                + "onsubmit=\"return confirm('Delete user " + id + "?');\">"
                + "<input type=\"hidden\" name=\"id\" value=\"" + id + "\">"
                + "<button class=\"link danger\" type=\"submit\">Delete</button></form>";
    }
}
