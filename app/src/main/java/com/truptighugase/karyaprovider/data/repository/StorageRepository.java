package com.truptighugase.karyaprovider.data.repository;

import androidx.annotation.NonNull;

import com.truptighugase.karyaprovider.data.ApiCallback;
import com.truptighugase.karyaprovider.data.ApiError;
import com.truptighugase.karyaprovider.data.SupabaseClient;
import com.truptighugase.karyaprovider.model.Booking;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Map;

import okhttp3.RequestBody;

/**
 * Supabase Storage.
 * <ul>
 * <li>"service-photos" (public bucket, JPEG only, 5 MB): service posters. RLS allows uploads only into the
 * folder named after the user's id, and providers.poster must start with that id.</li>
 * <li>"booking-photos" (private): the customer's problem photo, readable by the booking's provider.</li>
 * </ul>
 */
public class StorageRepository {

    public static final String SERVICE_PHOTOS = "service-photos";
    public static final String BOOKING_PHOTOS = "booking-photos";

    /** A URL plus the headers needed to download it. */
    public static final class AuthorizedUrl {
        public final String url;
        public final Map<String, String> headers;

        AuthorizedUrl(String url, Map<String, String> headers) {
            this.url = url;
            this.headers = headers;
        }
    }

    private final SupabaseClient client = SupabaseClient.get();

    /** Public URL of a poster path stored in providers.poster. */
    @NonNull
    public String servicePhotoUrl(@NonNull String posterPath) {
        return client.baseUrl() + SupabaseClient.STORAGE + "public/" + SERVICE_PHOTOS + "/" + posterPath;
    }

    public void uploadServicePhoto(@NonNull byte[] jpeg, @NonNull ApiCallback<String> callback) {
        client.runAsync(() -> uploadServicePhotoSync(jpeg), callback);
    }

    /** Gives a short-lived authorised URL for the customer's photo of a booking. */
    public void bookingPhoto(@NonNull Booking booking, @NonNull ApiCallback<AuthorizedUrl> callback) {
        client.runAsync(() -> new AuthorizedUrl(
                client.baseUrl() + SupabaseClient.STORAGE + "authenticated/" + BOOKING_PHOTOS + "/" + booking.photoPath(),
                client.authHeaders()), callback);
    }

    /**
     * Background thread only. Uploads into "&lt;user id&gt;/&lt;time&gt;.jpg" and returns that path. A new name is used
     * each time because the bucket has no UPDATE policy, so overwriting (upsert) is not allowed.
     */
    @NonNull
    String uploadServicePhotoSync(@NonNull byte[] jpeg) throws ApiError, IOException {
        String uid = client.session().userId();
        if (uid.isEmpty()) throw ApiError.sessionExpired();
        String path = uid + "/" + System.currentTimeMillis() + ".jpg";
        client.execute(SupabaseClient.Call.user("POST", SupabaseClient.STORAGE + SERVICE_PHOTOS + "/" + path,
                RequestBody.create(jpeg, SupabaseClient.JPEG)).header("x-upsert", "false"));
        return path;
    }

    /**
     * Background thread only. Deletes every service photo in the user's own folder of "service-photos"
     * (Storage RLS allows listing and deleting only there). Used before deleting the account, because removing
     * the auth user does not remove Storage objects. Throws if the photos can't be listed or deleted.
     */
    void deleteAllMyServicePhotosSync() throws ApiError, IOException, JSONException {
        String uid = client.session().userId();
        if (uid.isEmpty()) throw ApiError.sessionExpired();
        final int page = 1000;
        while (true) {
            JSONObject listBody = new JSONObject().put("prefix", uid).put("limit", page).put("offset", 0);
            JSONArray objects = client.executeArray(SupabaseClient.Call.user("POST",
                    SupabaseClient.STORAGE + "list/" + SERVICE_PHOTOS, SupabaseClient.json(listBody)));
            JSONArray paths = new JSONArray();
            for (int i = 0; i < objects.length(); i++) {
                JSONObject o = objects.getJSONObject(i);
                // Sub-folders come back with a null id; this bucket has none, so only files are deleted.
                if (o.isNull("id")) continue;
                paths.put(uid + "/" + o.getString("name"));
            }
            if (paths.length() == 0) return;
            client.execute(SupabaseClient.Call.user("DELETE", SupabaseClient.STORAGE + SERVICE_PHOTOS,
                    SupabaseClient.json(new JSONObject().put("prefixes", paths))));
            // Deleted files leave the listing, so the next round starts at offset 0 again.
            if (objects.length() < page) return;
        }
    }

    /** Background thread only. Best effort: a photo that can't be deleted is only wasted space. */
    void deleteServicePhotoQuietly(String path) {
        String uid = client.session().userId();
        if (path == null || path.isEmpty() || !path.startsWith(uid + "/")) return;
        try {
            client.execute(SupabaseClient.Call.user("DELETE", SupabaseClient.STORAGE + SERVICE_PHOTOS + "/" + path, null));
        } catch (ApiError | IOException ignored) {
            // Leave it.
        }
    }
}
