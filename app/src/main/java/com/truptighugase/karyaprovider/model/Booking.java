package com.truptighugase.karyaprovider.model;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * A row of public.bookings. The app never writes this table directly: customers create bookings with
 * create_booking() and the status only changes through set_booking_status() / confirm_payment().
 */
public class Booking {

    public static final String REQUESTED = "requested";
    public static final String ACCEPTED = "accepted";
    public static final String ON_THE_WAY = "on_the_way";
    public static final String ARRIVED = "arrived";
    public static final String WORKING = "working";
    public static final String COMPLETED = "completed";
    public static final String DECLINED = "declined";
    public static final String CANCELLED = "cancelled";

    public static final String PAYMENT_UNPAID = "unpaid";
    public static final String PAYMENT_SUBMITTED = "submitted";
    public static final String PAYMENT_PAID = "paid";

    /** Same as the consumer app (Pojo/Booking.java), so both sides show the same amount. */
    public static final int VISITING_FEE = 50;
    public static final int GST_PERCENT = 18;

    public long id;
    public String customerId = "";
    public String customer = "";
    public String customerPhone = "";
    public String providerUserId = "";
    public long providerId;
    public String provider = "";
    public String providerPhone = "";
    public String serviceId = "";
    public String service = "";
    public String address = "";
    public String landmark = "";
    public String problem = "";
    public boolean hasPhoto;
    public long scheduledMs;
    public int price;
    public int discount;
    public String coupon = "";
    public String status = REQUESTED;
    public String cancelledBy = "";
    public String paymentStatus = PAYMENT_UNPAID;
    public String paymentMethod = "";
    public String paymentRef = "";
    public long paidMs;
    public boolean reviewed;
    public String createdAt = "";

    public static Booking fromJson(JSONObject o) {
        Booking b = new Booking();
        b.id = o.optLong("id");
        b.customerId = o.optString("customer_id");
        b.customer = o.optString("customer");
        b.customerPhone = o.optString("customer_phone");
        b.providerUserId = o.optString("provider_user_id");
        b.providerId = o.optLong("provider_id");
        b.provider = o.optString("provider");
        b.providerPhone = o.optString("provider_phone");
        b.serviceId = o.optString("service_id");
        b.service = o.optString("service");
        b.address = o.optString("address");
        b.landmark = o.optString("landmark");
        b.problem = o.optString("problem");
        b.hasPhoto = o.optBoolean("has_photo");
        b.scheduledMs = o.optLong("scheduled_ms");
        b.price = o.optInt("price");
        b.discount = o.optInt("discount");
        b.coupon = o.optString("coupon");
        b.status = o.optString("status", REQUESTED);
        b.cancelledBy = o.optString("cancelled_by");
        b.paymentStatus = o.optString("payment_status", PAYMENT_UNPAID);
        b.paymentMethod = o.optString("payment_method");
        b.paymentRef = o.optString("payment_ref");
        b.paidMs = o.optLong("paid_ms");
        b.reviewed = o.optBoolean("reviewed");
        b.createdAt = o.optString("created_at");
        return b;
    }

    /**
     * The statuses the provider may move this booking to, exactly as set_booking_status() allows:
     * requested→accepted|declined, accepted→on_the_way|cancelled, on_the_way→arrived|cancelled,
     * arrived→working, working→completed.
     */
    public List<String> allowedNextStatuses() {
        List<String> next = new ArrayList<>();
        switch (status) {
            case REQUESTED:
                next.add(ACCEPTED);
                next.add(DECLINED);
                break;
            case ACCEPTED:
                next.add(ON_THE_WAY);
                next.add(CANCELLED);
                break;
            case ON_THE_WAY:
                next.add(ARRIVED);
                next.add(CANCELLED);
                break;
            case ARRIVED:
                next.add(WORKING);
                break;
            case WORKING:
                next.add(COMPLETED);
                break;
            default:
                return Collections.emptyList();
        }
        return next;
    }

    public boolean canMoveTo(String newStatus) {
        return allowedNextStatuses().contains(newStatus);
    }

    public boolean isPending() {
        return REQUESTED.equals(status);
    }

    /** Accepted and not finished yet. */
    public boolean isInProgress() {
        return ACCEPTED.equals(status) || ON_THE_WAY.equals(status) || ARRIVED.equals(status) || WORKING.equals(status);
    }

    public boolean isCompleted() {
        return COMPLETED.equals(status);
    }

    public boolean isClosed() {
        return DECLINED.equals(status) || CANCELLED.equals(status);
    }

    public boolean isPaid() {
        return PAYMENT_PAID.equals(paymentStatus);
    }

    public boolean isPaymentSubmitted() {
        return PAYMENT_SUBMITTED.equals(paymentStatus);
    }

    public int gst() {
        return Math.round((price + VISITING_FEE - discount) * GST_PERCENT / 100f);
    }

    /** What the customer pays. */
    public int total() {
        return price + VISITING_FEE - discount + gst();
    }

    /** The booking number both apps show. */
    public String code() {
        return "KRY" + id;
    }

    public String dateText() {
        return new SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH).format(new Date(scheduledMs));
    }

    /** Path of the customer's problem photo in the private "booking-photos" bucket. */
    public String photoPath() {
        return customerId + "/" + id + ".jpg";
    }

    public static String statusLabel(String status) {
        switch (status) {
            case REQUESTED:
                return "Pending";
            case ACCEPTED:
                return "Accepted";
            case ON_THE_WAY:
                return "On the way";
            case ARRIVED:
                return "Arrived";
            case WORKING:
                return "Working";
            case COMPLETED:
                return "Completed";
            case DECLINED:
                return "Declined";
            case CANCELLED:
                return "Cancelled";
            default:
                return status;
        }
    }
}
