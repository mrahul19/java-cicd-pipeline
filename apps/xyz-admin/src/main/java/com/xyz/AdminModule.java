package com.xyz;

/**
 * A user account on the XYZ course platform, as managed by an admin.
 * Field names follow the original course sample (user_id, user_name, ...).
 */
public class AdminModule {

    private int user_id;
    private String user_name;
    private String user_emailId;
    private int age;

    public AdminModule() {
    }

    public AdminModule(int userId, String userName, String userEmailId, int age) {
        this.user_id = userId;
        this.user_name = userName;
        this.user_emailId = userEmailId;
        this.age = age;
    }

    public int getUser_id() {
        return user_id;
    }

    public void setUser_id(int user_id) {
        this.user_id = user_id;
    }

    public String getUser_name() {
        return user_name;
    }

    public void setUser_name(String user_name) {
        this.user_name = user_name;
    }

    public String getUser_emailId() {
        return user_emailId;
    }

    public void setUser_emailId(String user_emailId) {
        this.user_emailId = user_emailId;
    }

    public int getAge() {
        return age;
    }

    public void setAge(int age) {
        this.age = age;
    }
}
