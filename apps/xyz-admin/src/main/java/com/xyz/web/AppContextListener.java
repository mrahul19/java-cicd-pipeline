package com.xyz.web;

import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;

import com.xyz.dataAccessObject.AdminDataAccessObject;
import com.xyz.dataAccessObject.AdminDataImp;

/** Creates the shared user store when the app starts, with a few sample users. */
@WebListener
public class AppContextListener implements ServletContextListener {

    static final String DAO_ATTRIBUTE = "userStore";

    @Override
    public void contextInitialized(ServletContextEvent event) {
        AdminDataAccessObject store = new AdminDataImp();
        seed(store);
        event.getServletContext().setAttribute(DAO_ATTRIBUTE, store);
    }

    static void seed(AdminDataAccessObject store) {
        store.add("Asha Rao", "asha.rao@example.com", 29);
        store.add("Daniel Kim", "daniel.kim@example.com", 34);
        store.add("Meera Iyer", "meera.iyer@example.com", 22);
    }
}
