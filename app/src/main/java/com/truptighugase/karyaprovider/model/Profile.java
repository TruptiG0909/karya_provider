package com.truptighugase.karyaprovider.model;

import org.json.JSONObject;

/**
 * A row of public.profiles. Created by the karya_new_user trigger from the signup metadata;
 * "role" is set by the server and cannot be changed by the app (no UPDATE grant on that column).
 */
public class Profile {

    public static final String ROLE_PROVIDER = "provider";
    public static final String ROLE_USER = "user";

    public String id = "";
    public String role = ROLE_USER;
    public String username = "";
    public String name = "";
    public String mobileno = "";
    public String emailid = "";
    public String gender = "";
    public String upiId = "";
    public String createdAt = "";

    public static Profile fromJson(JSONObject o) {
        Profile p = new Profile();
        p.id = o.optString("id");
        p.role = o.optString("role", ROLE_USER);
        p.username = o.optString("username");
        p.name = o.optString("name");
        p.mobileno = o.optString("mobileno");
        p.emailid = o.optString("emailid");
        p.gender = o.optString("gender");
        p.upiId = o.optString("upi_id");
        p.createdAt = o.optString("created_at");
        return p;
    }

    public boolean isProvider() {
        return ROLE_PROVIDER.equals(role);
    }

    /** The name to greet the provider with. */
    public String displayName() {
        return name.isEmpty() ? username : name;
    }
}
