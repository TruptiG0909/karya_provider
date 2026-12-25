package com.truptighugase.karyaprovider.data.repository;

import androidx.annotation.NonNull;

import com.truptighugase.karyaprovider.data.ApiCallback;
import com.truptighugase.karyaprovider.data.ApiError;
import com.truptighugase.karyaprovider.data.SupabaseClient;
import com.truptighugase.karyaprovider.model.Profile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;

/** Reads and updates the logged-in user's row in public.profiles (RLS: only their own row). */
public class ProfileRepository {

    private final SupabaseClient client = SupabaseClient.get();

    public void getMyProfile(@NonNull ApiCallback<Profile> callback) {
        client.runAsync(this::fetchMyProfileSync, callback);
    }

    /**
     * Saves the columns the app may change (name, mobileno, gender, upi_id). Email, username and role are
     * not writable by the app.
     */
    public void updateMyProfile(@NonNull String name, @NonNull String mobileno, @NonNull String gender,
                                @NonNull String upiId, @NonNull ApiCallback<Profile> callback) {
        client.runAsync(() -> {
            String uid = client.session().userId();
            JSONObject body = new JSONObject()
                    .put("name", name)
                    .put("mobileno", mobileno)
                    .put("gender", gender)
                    .put("upi_id", upiId);
            JSONArray rows = client.executeArray(SupabaseClient.Call
                    .user("PATCH", SupabaseClient.REST + "profiles?id=eq." + uid, SupabaseClient.json(body))
                    .returnRows());
            if (rows.length() == 0) throw new ApiError(ApiError.Kind.AUTH, "Your profile couldn't be updated.");
            return Profile.fromJson(rows.getJSONObject(0));
        }, callback);
    }

    /** Background thread only. */
    @NonNull
    Profile fetchMyProfileSync() throws ApiError, IOException, JSONException {
        String uid = client.session().userId();
        if (uid.isEmpty()) throw ApiError.sessionExpired();
        JSONArray rows = client.executeArray(SupabaseClient.Call
                .user("GET", SupabaseClient.REST + "profiles?select=*&id=eq." + uid, null));
        if (rows.length() == 0) {
            throw new ApiError(ApiError.Kind.AUTH, "No profile was found for this account. Please register again or contact support.");
        }
        return Profile.fromJson(rows.getJSONObject(0));
    }
}
