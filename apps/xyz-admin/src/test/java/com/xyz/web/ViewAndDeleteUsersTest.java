package com.xyz.web;

import static com.xyz.web.ServletTestSupport.captureBody;
import static com.xyz.web.ServletTestSupport.request;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.io.StringWriter;
import java.util.Map;

import javax.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.xyz.dataAccessObject.AdminDataAccessObject;
import com.xyz.dataAccessObject.AdminDataImp;

class ViewAndDeleteUsersTest {

    private AdminDataAccessObject store;
    private ViewUsersServlet view;
    private DeleteUserServlet delete;
    private HttpServletResponse response;
    private StringWriter body;

    @BeforeEach
    void setUp() throws Exception {
        store = new AdminDataImp();
        view = new ViewUsersServlet(store);
        view.init();
        delete = new DeleteUserServlet(store);
        delete.init();
        response = mock(HttpServletResponse.class);
        body = captureBody(response);
    }

    @Test
    void listsAllUsersWithDeleteButtons() throws Exception {
        AppContextListener.seed(store);
        view.doGet(request(Map.of()), response);
        String html = body.toString();
        verify(response).setStatus(HttpServletResponse.SC_OK);
        assertTrue(html.contains("3 users"));
        assertTrue(html.contains("asha.rao@example.com"));
        assertTrue(html.contains("action=\"deleteUser\""));
    }

    @Test
    void emptyStoreShowsHint() throws Exception {
        view.doGet(request(Map.of()), response);
        assertTrue(body.toString().contains("No users yet"));
    }

    @Test
    void listShowsDeletedNotice() throws Exception {
        view.doGet(request(Map.of("deleted", "7")), response);
        assertTrue(body.toString().contains("User 7 deleted."));
    }

    @Test
    void deletedNoticeIgnoresNonNumericValues() throws Exception {
        view.doGet(request(Map.of("deleted", "<b>x</b>")), response);
        assertFalse(body.toString().contains("deleted."));
    }

    @Test
    void showsOneUserById() throws Exception {
        int id = store.add("Daniel Kim", "daniel@example.com", 34).getUser_id();
        view.doGet(request(Map.of("id", String.valueOf(id), "added", "1")), response);
        assertTrue(body.toString().contains("daniel@example.com"));
        assertTrue(body.toString().contains("User added."));
    }

    @Test
    void unknownIdIs404() throws Exception {
        view.doGet(request(Map.of("id", "999")), response);
        verify(response).setStatus(HttpServletResponse.SC_NOT_FOUND);
    }

    @Test
    void nonNumericIdIs400() throws Exception {
        view.doGet(request(Map.of("id", "x")), response);
        verify(response).setStatus(HttpServletResponse.SC_BAD_REQUEST);
    }

    @Test
    void userTextIsHtmlEscaped() throws Exception {
        store.add("<img src=x onerror=alert(1)>", "evil@example.com", 30);
        view.doGet(request(Map.of()), response);
        assertFalse(body.toString().contains("<img src=x"));
        assertTrue(body.toString().contains("&lt;img src=x onerror=alert(1)&gt;"));
    }

    @Test
    void deleteRemovesUserAndRedirects() throws Exception {
        int id = store.add("Meera", "meera@example.com", 22).getUser_id();
        delete.doPost(request(Map.of("id", String.valueOf(id))), response);
        assertNull(store.read(id));
        verify(response).sendRedirect("/viewUsers?deleted=" + id);
    }

    @Test
    void deleteUnknownIdIs404() throws Exception {
        int id = store.add("Keep", "keep@example.com", 22).getUser_id();
        delete.doPost(request(Map.of("id", "424242")), response);
        verify(response).setStatus(HttpServletResponse.SC_NOT_FOUND);
        assertNotNull(store.read(id));
    }

    @Test
    void deleteWithBadIdIs400() throws Exception {
        delete.doPost(request(Map.of()), response);
        verify(response).setStatus(HttpServletResponse.SC_BAD_REQUEST);
    }
}
