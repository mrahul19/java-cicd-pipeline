package com.xyz.dataAccessObject;

import java.util.List;

import com.xyz.AdminModule;

/** Storage for user accounts. */
public interface AdminDataAccessObject {

    /** Stores a user under its own id. Fails if the id or email is already taken. */
    void create(AdminModule user);

    /** Stores a new user under the next free id and returns it. Fails if the email is already taken. */
    AdminModule add(String name, String email, int age);

    /** Returns the user with this id, or null. */
    AdminModule read(int user_id);

    /** Returns every user, ordered by id. */
    List<AdminModule> readAll();

    /** Removes this user (original course signature). */
    void delete(AdminModule user);

    /** Removes the user with this id. Returns false if there was none. */
    boolean delete(int user_id);
}
