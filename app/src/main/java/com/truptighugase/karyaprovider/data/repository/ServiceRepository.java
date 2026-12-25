package com.truptighugase.karyaprovider.data.repository;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.truptighugase.karyaprovider.data.ApiCallback;
import com.truptighugase.karyaprovider.data.ApiError;
import com.truptighugase.karyaprovider.data.SupabaseClient;
import com.truptighugase.karyaprovider.model.ProviderService;
import com.truptighugase.karyaprovider.util.ImageUtils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The provider's services: their rows in public.providers. RLS lets everyone read services, but only the owner
 * (auth.uid() = user_id) can add, change or delete them, and only accounts whose profile role is "provider" can add.
 * Every query here is also filtered by user_id, so the app never shows or touches other providers' rows.
 */
public class ServiceRepository {

    private static final String TABLE = SupabaseClient.REST + "providers";

    private final SupabaseClient client = SupabaseClient.get();
    private final StorageRepository storage = new StorageRepository();

    public void getMyServices(@NonNull ApiCallback<List<ProviderService>> callback) {
        client.runAsync(this::fetchMyServicesSync, callback);
    }

    /**
     * Adds or updates the service. If newPhoto is given it is compressed, uploaded to Storage and its path saved
     * in "poster"; the old photo is then removed. If saving fails the new upload is removed again.
     */
    public void saveService(@NonNull Context context, @NonNull ProviderService service, @Nullable Uri newPhoto,
                            @NonNull ApiCallback<ProviderService> callback) {
        Context app = context.getApplicationContext();
        client.runAsync(() -> {
            String oldPoster = service.poster;
            String uploaded = null;
            if (newPhoto != null) {
                byte[] jpeg;
                try {
                    jpeg = ImageUtils.toUploadJpeg(app, newPhoto);
                } catch (IOException e) {
                    throw new ApiError(ApiError.Kind.VALIDATION,
                            e.getMessage() == null ? "Couldn't read the photo." : e.getMessage());
                }
                uploaded = storage.uploadServicePhotoSync(jpeg);
                service.poster = uploaded;
            }
            try {
                ProviderService saved = service.isNew() ? insertSync(service) : updateSync(service);
                if (uploaded != null && oldPoster != null && !oldPoster.isEmpty() && !oldPoster.equals(uploaded)) {
                    storage.deleteServicePhotoQuietly(oldPoster);
                }
                return saved;
            } catch (ApiError | IOException | JSONException e) {
                if (uploaded != null) {
                    storage.deleteServicePhotoQuietly(uploaded);
                    service.poster = oldPoster;
                }
                throw e;
            }
        }, callback);
    }

    /** Shows (true) or hides (false) the service from customers without deleting it. */
    public void setAvailable(long serviceId, boolean available, @NonNull ApiCallback<ProviderService> callback) {
        client.runAsync(() -> patchSync(serviceId, new JSONObject().put("available", available)), callback);
    }

    /**
     * Deletes the service. Its reviews are deleted with it (ON DELETE CASCADE); existing bookings stay, with
     * provider_id set to null (ON DELETE SET NULL).
     */
    public void deleteService(@NonNull ProviderService service, @NonNull ApiCallback<Void> callback) {
        client.runAsync(() -> {
            String uid = client.session().userId();
            JSONArray rows = client.executeArray(SupabaseClient.Call
                    .user("DELETE", TABLE + "?id=eq." + service.id + "&user_id=eq." + uid, null)
                    .returnRows());
            if (rows.length() == 0) throw notFound();
            storage.deleteServicePhotoQuietly(service.poster);
            return null;
        }, callback);
    }

    // ------------------------------------------------------------------ background-thread helpers

    @NonNull
    List<ProviderService> fetchMyServicesSync() throws ApiError, IOException, JSONException {
        String uid = client.session().userId();
        if (uid.isEmpty()) throw ApiError.sessionExpired();
        JSONArray rows = client.executeArray(SupabaseClient.Call
                .user("GET", TABLE + "?select=*&user_id=eq." + uid + "&order=id.desc", null));
        List<ProviderService> list = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) list.add(ProviderService.fromJson(rows.getJSONObject(i)));
        return list;
    }

    private ProviderService insertSync(ProviderService service) throws ApiError, IOException, JSONException {
        JSONArray rows = client.executeArray(SupabaseClient.Call
                .user("POST", TABLE, SupabaseClient.json(service.toWriteJson()))
                .returnRows());
        if (rows.length() == 0) throw notFound();
        return ProviderService.fromJson(rows.getJSONObject(0));
    }

    private ProviderService updateSync(ProviderService service) throws ApiError, IOException, JSONException {
        return patchSync(service.id, service.toWriteJson());
    }

    private ProviderService patchSync(long id, JSONObject changes) throws ApiError, IOException, JSONException {
        String uid = client.session().userId();
        JSONArray rows = client.executeArray(SupabaseClient.Call
                .user("PATCH", TABLE + "?id=eq." + id + "&user_id=eq." + uid, SupabaseClient.json(changes))
                .returnRows());
        // RLS turns "not yours" into "no rows", so an empty answer means it wasn't changed.
        if (rows.length() == 0) throw notFound();
        return ProviderService.fromJson(rows.getJSONObject(0));
    }

    private static ApiError notFound() {
        return new ApiError(ApiError.Kind.AUTH, "This service no longer exists or doesn't belong to you. Pull down to refresh.");
    }
}
