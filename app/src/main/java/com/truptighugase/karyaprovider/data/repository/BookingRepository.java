package com.truptighugase.karyaprovider.data.repository;

import androidx.annotation.NonNull;

import com.truptighugase.karyaprovider.data.ApiCallback;
import com.truptighugase.karyaprovider.data.ApiError;
import com.truptighugase.karyaprovider.data.SupabaseClient;
import com.truptighugase.karyaprovider.model.Booking;
import com.truptighugase.karyaprovider.model.DashboardStats;
import com.truptighugase.karyaprovider.model.ProviderService;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The provider's bookings. RLS shows a booking only to its customer and its provider; the queries here are also
 * filtered by provider_user_id. Bookings are changed only through the existing database functions
 * set_booking_status() and confirm_payment(), which check the caller and the allowed status changes on the server.
 */
public class BookingRepository {

    private static final String TABLE = SupabaseClient.REST + "bookings";
    private static final int RECENT_COUNT = 5;

    private final SupabaseClient client = SupabaseClient.get();

    public void getMyBookings(@NonNull ApiCallback<List<Booking>> callback) {
        client.runAsync(this::fetchMyBookingsSync, callback);
    }

    public void getBooking(long bookingId, @NonNull ApiCallback<Booking> callback) {
        client.runAsync(() -> {
            String uid = client.session().userId();
            JSONArray rows = client.executeArray(SupabaseClient.Call
                    .user("GET", TABLE + "?select=*&id=eq." + bookingId + "&provider_user_id=eq." + uid, null));
            if (rows.length() == 0) throw new ApiError(ApiError.Kind.AUTH, "Booking not found.");
            return Booking.fromJson(rows.getJSONObject(0));
        }, callback);
    }

    /** Moves the booking to newStatus. Only the changes set_booking_status() allows are sent. */
    public void updateStatus(@NonNull Booking booking, @NonNull String newStatus, @NonNull ApiCallback<Booking> callback) {
        if (!booking.canMoveTo(newStatus)) {
            callback.onError(new ApiError(ApiError.Kind.VALIDATION, "This booking can't be marked as \""
                    + Booking.statusLabel(newStatus) + "\" now. Pull down to refresh."));
            return;
        }
        client.runAsync(() -> callBookingFunction("set_booking_status",
                new JSONObject().put("p_id", booking.id).put("p_status", newStatus)), callback);
    }

    /** For a completed booking: confirms (true) or rejects (false) the payment the customer reported. */
    public void confirmPayment(@NonNull Booking booking, boolean received, @NonNull ApiCallback<Booking> callback) {
        client.runAsync(() -> callBookingFunction("confirm_payment",
                new JSONObject().put("p_id", booking.id).put("p_received", received)), callback);
    }

    /** Counts for the dashboard, from the provider's services and bookings. */
    public void getDashboardStats(@NonNull ApiCallback<DashboardStats> callback) {
        ServiceRepository services = new ServiceRepository();
        client.runAsync(() -> {
            List<ProviderService> myServices = services.fetchMyServicesSync();
            List<Booking> myBookings = fetchMyBookingsSync();
            return DashboardStats.from(myServices, myBookings, RECENT_COUNT);
        }, callback);
    }

    // ------------------------------------------------------------------ background-thread helpers

    private List<Booking> fetchMyBookingsSync() throws ApiError, IOException, JSONException {
        String uid = client.session().userId();
        if (uid.isEmpty()) throw ApiError.sessionExpired();
        JSONArray rows = client.executeArray(SupabaseClient.Call
                .user("GET", TABLE + "?select=*&provider_user_id=eq." + uid + "&order=id.desc", null));
        List<Booking> list = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) list.add(Booking.fromJson(rows.getJSONObject(i)));
        return list;
    }

    private Booking callBookingFunction(String function, JSONObject args) throws ApiError, IOException, JSONException {
        JSONObject row = client.executeObject(SupabaseClient.Call
                .user("POST", SupabaseClient.RPC + function, SupabaseClient.json(args)));
        return Booking.fromJson(row);
    }
}
