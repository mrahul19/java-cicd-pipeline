package com.abc.web;

import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;

import com.abc.dataAccessObject.RetailAccessObject;
import com.abc.dataAccessObject.RetailDataImp;

/** Creates the shared product store when the app starts, with a few sample products. */
@WebListener
public class AppContextListener implements ServletContextListener {

    static final String DAO_ATTRIBUTE = "productStore";

    @Override
    public void contextInitialized(ServletContextEvent event) {
        RetailAccessObject store = new RetailDataImp();
        seed(store);
        event.getServletContext().setAttribute(DAO_ATTRIBUTE, store);
    }

    static void seed(RetailAccessObject store) {
        store.add("Denim jacket", "Classic blue trucker jacket", 4999);
        store.add("Slim-fit jeans", "Stretch denim, dark wash", 2999);
        store.add("Cotton t-shirt", "Crew neck, organic cotton", 799);
    }
}
