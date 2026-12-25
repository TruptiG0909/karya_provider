package com.truptighugase.karyaprovider.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;

/**
 * Keeps the Supabase Auth session (access + refresh token), encrypted with {@link TokenCipher},
 * and renews the access token when it is about to expire. Thread-safe: the refresh runs at most once at a time.
 */
public final class SessionManager {

    /** Same file name as in res/xml/backup_rules.xml and data_extraction_rules.xml (excluded from backups). */
    static final String PREFS = "karya_provider_session";
    private static final String KEY_SESSION = "session";
    /** Renew a minute early so the token doesn't expire on the way to the server. */
    private static final long EARLY_REFRESH_MS = 60_000;

    /** The stored login. */
    public static final class Session {
        public final String accessToken;
        public final String refreshToken;
        public final long expiresAtMs;
        public final String userId;
        public final String email;

        Session(String accessToken, String refreshToken, long expiresAtMs, String userId, String email) {
            this.accessToken = accessToken;
            this.refreshToken = refreshToken;
            this.expiresAtMs = expiresAtMs;
            this.userId = userId;
            this.email = email;
        }
    }

    private final SharedPreferences prefs;
    @Nullable
    private volatile Session cached;
    private volatile boolean loaded;

    SessionManager(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    @Nullable
    public synchronized Session current() {
        if (!loaded) {
            cached = read();
            loaded = true;
        }
        return cached;
    }

    public boolean hasSession() {
        return current() != null;
    }

    @NonNull
    public String userId() {
        Session s = current();
        return s == null ? "" : s.userId;
    }

    /**
     * Saves the session Supabase Auth answered with ({"access_token", "refresh_token", "expires_in", "user": {...}}).
     *
     * @return false if the answer holds no session (e.g. the email must be confirmed first).
     */
    public synchronized boolean save(JSONObject json) {
        JSONObject user = json.optJSONObject("user");
        String access = json.optString("access_token");
        String refresh = json.optString("refresh_token");
        if (access.isEmpty() || refresh.isEmpty() || user == null) return false;
        long expiresAt;
        if (json.optLong("expires_at") > 0) {
            expiresAt = json.optLong("expires_at") * 1000L;
        } else {
            expiresAt = System.currentTimeMillis() + json.optLong("expires_in", 3600) * 1000L;
        }
        Session session = new Session(access, refresh, expiresAt, user.optString("id"), user.optString("email"));
        write(session);
        cached = session;
        loaded = true;
        return true;
    }

    public synchronized void clear() {
        prefs.edit().clear().apply();
        cached = null;
        loaded = true;
    }

    /** Called on a background thread. Gives a valid access token, renewing it first if needed. */
    synchronized String validAccessToken(SupabaseClient client) throws ApiError, IOException {
        Session s = current();
        if (s == null) throw ApiError.sessionExpired();
        if (System.currentTimeMillis() < s.expiresAtMs - EARLY_REFRESH_MS) return s.accessToken;
        return refresh(client, s);
    }

    /** Called after the server refused rejectedToken with 401. Renews unless another thread already did. */
    synchronized String refreshAfterRejection(SupabaseClient client, String rejectedToken) throws ApiError, IOException {
        Session s = current();
        if (s == null) throw ApiError.sessionExpired();
        if (!s.accessToken.equals(rejectedToken)) return s.accessToken;
        return refresh(client, s);
    }

    private String refresh(SupabaseClient client, Session s) throws ApiError, IOException {
        JSONObject body = new JSONObject();
        try {
            body.put("refresh_token", s.refreshToken);
        } catch (JSONException e) {
            throw ApiError.parse();
        }
        JSONObject answer;
        try {
            answer = client.authTokenRefresh(body);
        } catch (ApiError e) {
            // The refresh token was revoked or expired: the user has to log in again.
            if (e.getHttpCode() == 400 || e.getHttpCode() == 401 || e.getHttpCode() == 403) {
                clear();
                throw ApiError.sessionExpired();
            }
            throw e;
        }
        if (!save(answer)) {
            clear();
            throw ApiError.sessionExpired();
        }
        Session renewed = current();
        if (renewed == null) throw ApiError.sessionExpired();
        return renewed.accessToken;
    }

    @Nullable
    private Session read() {
        String plain = TokenCipher.decrypt(prefs.getString(KEY_SESSION, null));
        if (plain == null) {
            // Missing, or the Keystore key changed (e.g. restored to a new phone): forget it.
            if (prefs.contains(KEY_SESSION)) prefs.edit().clear().apply();
            return null;
        }
        try {
            JSONObject o = new JSONObject(plain);
            return new Session(o.getString("access_token"), o.getString("refresh_token"),
                    o.getLong("expires_at_ms"), o.getString("user_id"), o.optString("email"));
        } catch (JSONException e) {
            prefs.edit().clear().apply();
            return null;
        }
    }

    private void write(Session s) {
        try {
            JSONObject o = new JSONObject()
                    .put("access_token", s.accessToken)
                    .put("refresh_token", s.refreshToken)
                    .put("expires_at_ms", s.expiresAtMs)
                    .put("user_id", s.userId)
                    .put("email", s.email);
            String encrypted = TokenCipher.encrypt(o.toString());
            // Without a working Keystore the session is kept in memory only, never in plain text on disk.
            if (encrypted != null) prefs.edit().putString(KEY_SESSION, encrypted).apply();
        } catch (JSONException ignored) {
            // Only strings and numbers are put, this can't happen.
        }
    }
}
