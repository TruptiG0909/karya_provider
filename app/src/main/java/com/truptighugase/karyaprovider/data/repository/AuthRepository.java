package com.truptighugase.karyaprovider.data.repository;

import androidx.annotation.NonNull;

import com.truptighugase.karyaprovider.data.ApiCallback;
import com.truptighugase.karyaprovider.data.ApiError;
import com.truptighugase.karyaprovider.data.SessionManager;
import com.truptighugase.karyaprovider.data.SupabaseClient;
import com.truptighugase.karyaprovider.model.Booking;
import com.truptighugase.karyaprovider.model.Profile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;

/**
 * Supabase Auth (GoTrue) for provider accounts.
 * <p>
 * Registration sends role = "provider" in the signup metadata; the existing karya_new_user trigger turns it
 * into the profiles row, exactly as the consumer project's partner app does. After every login the role is
 * checked against public.profiles (server data, not editable by the app), and customer accounts are logged out.
 */
public class AuthRepository {

    /** What happened after registering. */
    public enum SignUpResult {
        /** Logged in straight away (email confirmation is off). */
        SIGNED_IN,
        /** An email was sent; the user must confirm it, then log in. */
        CONFIRM_EMAIL
    }

    public static final String WRONG_ROLE_MESSAGE =
            "This is a customer account. Please use the Karya app, or register a provider account with a different email.";

    private final SupabaseClient client = SupabaseClient.get();
    private final ProfileRepository profiles = new ProfileRepository();
    private final StorageRepository storage = new StorageRepository();

    public boolean isSignedIn() {
        return client.session().hasSession();
    }

    @NonNull
    public String currentUserId() {
        return client.session().userId();
    }

    public void signIn(@NonNull String email, @NonNull String password, @NonNull ApiCallback<Profile> callback) {
        client.runAsync(() -> {
            JSONObject body = new JSONObject().put("email", email).put("password", password);
            JSONObject session = client.executeObject(SupabaseClient.Call
                    .anon("POST", SupabaseClient.AUTH + "token?grant_type=password", SupabaseClient.json(body)));
            if (!client.session().save(session)) throw ApiError.parse();
            return requireProvider();
        }, callback);
    }

    public void signUp(@NonNull String email, @NonNull String password, @NonNull String username,
                       @NonNull String name, @NonNull String mobileno, @NonNull String gender,
                       @NonNull ApiCallback<SignUpResult> callback) {
        client.runAsync(() -> {
            // These keys are read by the karya_new_user() trigger to fill public.profiles.
            JSONObject data = new JSONObject()
                    .put("role", Profile.ROLE_PROVIDER)
                    .put("username", username)
                    .put("name", name)
                    .put("mobileno", mobileno)
                    .put("gender", gender);
            JSONObject body = new JSONObject().put("email", email).put("password", password).put("data", data);
            JSONObject answer = client.executeObject(SupabaseClient.Call
                    .anon("POST", SupabaseClient.AUTH + "signup", SupabaseClient.json(body)));

            if (client.session().save(answer)) {
                requireProvider();
                return SignUpResult.SIGNED_IN;
            }
            // With email confirmation on, Supabase hides whether the email is taken: it answers with a user
            // that has no identities instead of an error.
            JSONObject user = answer.has("identities") ? answer : answer.optJSONObject("user");
            JSONArray identities = user == null ? null : user.optJSONArray("identities");
            if (identities != null && identities.length() == 0) {
                throw new ApiError(ApiError.Kind.VALIDATION,
                        "An account with this email already exists. Please log in instead.", 0, "user_already_exists");
            }
            return SignUpResult.CONFIRM_EMAIL;
        }, callback);
    }

    /**
     * Sends the "Reset password" email. Supabase answers the same way whether or not the email has an account,
     * so the app can't (and shouldn't) tell the user which it was.
     */
    public void sendPasswordReset(@NonNull String email, @NonNull ApiCallback<Void> callback) {
        client.runAsync(() -> {
            client.execute(SupabaseClient.Call.anon("POST", SupabaseClient.AUTH + "recover",
                    SupabaseClient.json(new JSONObject().put("email", email))));
            return null;
        }, callback);
    }

    /**
     * Finishes a password reset in the app: checks the code from the reset email (POST /verify, type "recovery"),
     * which logs the user in, then sets the new password (PUT /user) and checks the account is a provider.
     * If the code was already accepted earlier (and only setting the password failed), it isn't checked again,
     * because a code works only once.
     */
    public void resetPassword(@NonNull String email, @NonNull String code, @NonNull String newPassword,
                              @NonNull ApiCallback<Profile> callback) {
        client.runAsync(() -> {
            if (!hasRecoverySessionFor(email)) {
                JSONObject body = new JSONObject().put("type", "recovery").put("email", email).put("token", code);
                JSONObject session = client.executeObject(SupabaseClient.Call
                        .anon("POST", SupabaseClient.AUTH + "verify", SupabaseClient.json(body)));
                if (!client.session().save(session)) throw ApiError.parse();
            }
            client.execute(SupabaseClient.Call.user("PUT", SupabaseClient.AUTH + "user",
                    SupabaseClient.json(new JSONObject().put("password", newPassword))));
            return requireProvider();
        }, callback);
    }

    /** True if the stored login belongs to this email (the reset code was already accepted). */
    public boolean hasRecoverySessionFor(@NonNull String email) {
        SessionManager.Session s = client.session().current();
        return s != null && s.email.equalsIgnoreCase(email);
    }

    /** Sends the sign-up confirmation email again, for an account that hasn't confirmed its email yet. */
    public void resendConfirmation(@NonNull String email, @NonNull ApiCallback<Void> callback) {
        client.runAsync(() -> {
            client.execute(SupabaseClient.Call.anon("POST", SupabaseClient.AUTH + "resend",
                    SupabaseClient.json(new JSONObject().put("type", "signup").put("email", email))));
            return null;
        }, callback);
    }

    public static final String OPEN_BOOKINGS_MESSAGE =
            "You have open bookings. Finish or cancel them first, then delete your account.";

    /**
     * Deletes the account and its data for good:
     * <ol>
     * <li>refuses while the provider has open bookings (the database function checks this too);</li>
     * <li>deletes the provider's service photos from Storage, which the database can't remove;</li>
     * <li>calls the existing delete_account() function, which deletes the auth user. The database then deletes
     * the profile, services, reviews, bookings and messages linked to it (ON DELETE CASCADE).</li>
     * </ol>
     * The phone forgets the login afterwards.
     */
    public void deleteAccount(@NonNull ApiCallback<Void> callback) {
        client.runAsync(() -> {
            String uid = client.session().userId();
            if (uid.isEmpty()) throw ApiError.sessionExpired();
            String open = "(" + Booking.REQUESTED + "," + Booking.ACCEPTED + "," + Booking.ON_THE_WAY + ","
                    + Booking.ARRIVED + "," + Booking.WORKING + ")";
            JSONArray openBookings = client.executeArray(SupabaseClient.Call.user("GET", SupabaseClient.REST
                    + "bookings?select=id&provider_user_id=eq." + uid + "&status=in." + open + "&limit=1", null));
            if (openBookings.length() > 0) throw new ApiError(ApiError.Kind.VALIDATION, OPEN_BOOKINGS_MESSAGE);

            storage.deleteAllMyServicePhotosSync();
            client.execute(SupabaseClient.Call.user("POST", SupabaseClient.RPC + "delete_account", null));
            client.session().clear();
            return null;
        }, callback);
    }

    /** Ends the session on the server too. The phone forgets it whatever the server answers. */
    public void signOut(@NonNull ApiCallback<Void> callback) {
        client.runAsync(() -> {
            try {
                if (client.session().hasSession()) {
                    client.execute(SupabaseClient.Call.user("POST", SupabaseClient.AUTH + "logout?scope=local", null));
                }
            } catch (ApiError | IOException ignored) {
                // Already invalid or offline: logging out locally is enough.
            } finally {
                client.session().clear();
            }
            return null;
        }, callback);
    }

    /** Background thread only: loads the profile and refuses (and logs out) accounts that aren't providers. */
    @NonNull
    Profile requireProvider() throws ApiError, IOException, JSONException {
        Profile profile = profiles.fetchMyProfileSync();
        if (!profile.isProvider()) {
            try {
                client.execute(SupabaseClient.Call.user("POST", SupabaseClient.AUTH + "logout?scope=local", null));
            } catch (ApiError | IOException ignored) {
                // Clearing locally below is what matters.
            }
            client.session().clear();
            throw new ApiError(ApiError.Kind.WRONG_ROLE, WRONG_ROLE_MESSAGE);
        }
        return profile;
    }

    /** Checks the stored session on app start: renews the token if needed and re-checks the role. */
    public void verifySession(@NonNull ApiCallback<Profile> callback) {
        client.runAsync(this::requireProvider, callback);
    }
}
