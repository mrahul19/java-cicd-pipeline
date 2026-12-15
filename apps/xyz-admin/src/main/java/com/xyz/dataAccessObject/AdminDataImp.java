package com.xyz.dataAccessObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

import com.xyz.AdminModule;

/**
 * In-memory user store. Thread-safe, because Tomcat serves requests on many threads.
 * Emails are unique, compared without case.
 */
public class AdminDataImp implements AdminDataAccessObject {

    static final int FIRST_ID = 1;

    private final TreeMap<Integer, AdminModule> users = new TreeMap<>();

    @Override
    public synchronized void create(AdminModule user) {
        if (user == null) {
            throw new IllegalArgumentException("user must not be null");
        }
        if (users.containsKey(user.getUser_id())) {
            throw new IllegalArgumentException("user id " + user.getUser_id() + " already exists");
        }
        requireUniqueEmail(user.getUser_emailId());
        users.put(user.getUser_id(), user);
    }

    @Override
    public synchronized AdminModule add(String name, String email, int age) {
        requireUniqueEmail(email);
        int nextId = users.isEmpty() ? FIRST_ID : users.lastKey() + 1;
        AdminModule user = new AdminModule(nextId, name, email, age);
        users.put(nextId, user);
        return user;
    }

    @Override
    public synchronized AdminModule read(int user_id) {
        return users.get(user_id);
    }

    @Override
    public synchronized List<AdminModule> readAll() {
        return new ArrayList<>(users.values());
    }

    @Override
    public synchronized void delete(AdminModule user) {
        if (user != null) {
            users.remove(user.getUser_id(), user);
        }
    }

    @Override
    public synchronized boolean delete(int user_id) {
        return users.remove(user_id) != null;
    }

    private void requireUniqueEmail(String email) {
        if (email == null) {
            return;
        }
        String wanted = email.toLowerCase(Locale.ROOT);
        for (AdminModule existing : users.values()) {
            if (existing.getUser_emailId() != null
                    && existing.getUser_emailId().toLowerCase(Locale.ROOT).equals(wanted)) {
                throw new IllegalArgumentException("A user with email " + email + " already exists");
            }
        }
    }
}
