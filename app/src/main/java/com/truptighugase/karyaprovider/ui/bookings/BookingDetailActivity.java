package com.truptighugase.karyaprovider.ui.bookings;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.model.GlideUrl;
import com.bumptech.glide.load.model.LazyHeaders;
import com.google.android.material.button.MaterialButton;
import com.truptighugase.karyaprovider.R;
import com.truptighugase.karyaprovider.data.ApiCallback;
import com.truptighugase.karyaprovider.data.ApiError;
import com.truptighugase.karyaprovider.data.repository.BookingRepository;
import com.truptighugase.karyaprovider.data.repository.StorageRepository;
import com.truptighugase.karyaprovider.model.Booking;
import com.truptighugase.karyaprovider.ui.common.BaseActivity;
import com.truptighugase.karyaprovider.ui.common.DetailRows;
import com.truptighugase.karyaprovider.ui.common.EmptyState;
import com.truptighugase.karyaprovider.ui.common.StatusStyle;
import com.truptighugase.karyaprovider.util.Formats;

import java.util.Map;

/**
 * One booking with the actions the provider may take next. Every action goes through set_booking_status() or
 * confirm_payment(), the same database functions the consumer app's partner flavour uses, so customers see
 * each step in their Track Booking screen.
 */
public class BookingDetailActivity extends BaseActivity {

    private static final String EXTRA_ID = "booking_id";

    private final BookingRepository bookings = new BookingRepository();
    private final StorageRepository storage = new StorageRepository();
    private long bookingId;
    private boolean busy;
    private boolean photoShown;

    private SwipeRefreshLayout swipeRefresh;
    private View content;
    private EmptyState emptyState;
    private TextView service, status, banner, photoLabel;
    private ViewGroup summaryRows, customerRows, priceRows, contactButtons;
    private MaterialButton primaryButton, secondaryButton, callButton, mapButton;
    private ImageView problemPhoto;

    public static Intent intent(Context context, long bookingId) {
        return new Intent(context, BookingDetailActivity.class).putExtra(EXTRA_ID, bookingId);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_booking_detail);
        setupToolbar(getString(R.string.booking_details), true);
        bookingId = getIntent().getLongExtra(EXTRA_ID, 0);

        swipeRefresh = findViewById(R.id.swipeRefresh);
        swipeRefresh.setColorSchemeResources(R.color.deep_green, R.color.orange);
        swipeRefresh.setOnRefreshListener(this::load);
        content = findViewById(R.id.content);
        emptyState = new EmptyState(this);
        service = findViewById(R.id.service);
        status = findViewById(R.id.status);
        banner = findViewById(R.id.banner);
        summaryRows = findViewById(R.id.summaryRows);
        customerRows = findViewById(R.id.customerRows);
        priceRows = findViewById(R.id.priceRows);
        contactButtons = findViewById(R.id.contactButtons);
        primaryButton = findViewById(R.id.primaryButton);
        secondaryButton = findViewById(R.id.secondaryButton);
        callButton = findViewById(R.id.callButton);
        mapButton = findViewById(R.id.mapButton);
        photoLabel = findViewById(R.id.photoLabel);
        problemPhoto = findViewById(R.id.problemPhoto);
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        setLoading(true);
        bookings.getBooking(bookingId, new ApiCallback<Booking>() {
            @Override
            public void onSuccess(Booking b) {
                if (!isAlive()) return;
                setLoading(false);
                swipeRefresh.setRefreshing(false);
                emptyState.hide();
                content.setVisibility(View.VISIBLE);
                render(b);
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                setLoading(false);
                swipeRefresh.setRefreshing(false);
                if (error.isSessionExpired()) {
                    showError(error);
                } else if (content.getVisibility() != View.VISIBLE) {
                    emptyState.show("Couldn't open this booking", error.getMessage(), getString(R.string.retry),
                            BookingDetailActivity.this::load);
                } else {
                    showError(error, BookingDetailActivity.this::load);
                }
            }
        });
    }

    private void render(Booking b) {
        service.setText(b.service);
        StatusStyle.applyPill(status, b.status);

        summaryRows.removeAllViews();
        DetailRows.add(summaryRows, "Booking ID", b.code());
        DetailRows.add(summaryRows, "Date & time", b.dateText());

        customerRows.removeAllViews();
        DetailRows.add(customerRows, "Name", b.customer);
        // Like the consumer app, contact details are for accepted jobs only.
        if (b.isInProgress()) DetailRows.add(customerRows, "Phone", b.customerPhone);
        DetailRows.add(customerRows, "Address", b.address);
        if (!b.landmark.isEmpty()) DetailRows.add(customerRows, "Landmark", b.landmark);
        if (!b.problem.isEmpty()) DetailRows.add(customerRows, "Problem", b.problem);
        contactButtons.setVisibility(b.isInProgress() ? View.VISIBLE : View.GONE);
        callButton.setVisibility(b.customerPhone.isEmpty() ? View.GONE : View.VISIBLE);
        callButton.setOnClickListener(v -> open(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + b.customerPhone))));
        mapButton.setOnClickListener(v -> open(new Intent(Intent.ACTION_VIEW,
                Uri.parse("geo:0,0?q=" + Uri.encode(b.address)))));
        showPhoto(b);

        priceRows.removeAllViews();
        DetailRows.add(priceRows, "Service price", Formats.money(b.price));
        DetailRows.add(priceRows, "Visiting fee", Formats.money(Booking.VISITING_FEE));
        if (b.discount > 0) {
            DetailRows.add(priceRows, "Discount" + (b.coupon.isEmpty() ? "" : " (" + b.coupon + ")"), "− " + Formats.money(b.discount));
        }
        DetailRows.add(priceRows, "GST " + Booking.GST_PERCENT + "%", Formats.money(b.gst()));
        DetailRows.addBold(priceRows, "Customer pays", Formats.money(b.total()));
        DetailRows.add(priceRows, "Payment", paymentText(b));

        showActions(b);
    }

    private static String paymentText(Booking b) {
        if (b.isPaid()) return "Paid" + (b.paymentMethod.isEmpty() ? "" : " · " + b.paymentMethod);
        if (b.isPaymentSubmitted()) return "Customer says paid · " + b.paymentMethod;
        return "Not paid yet";
    }

    private void showPhoto(Booking b) {
        photoLabel.setVisibility(b.hasPhoto ? View.VISIBLE : View.GONE);
        problemPhoto.setVisibility(b.hasPhoto ? View.VISIBLE : View.GONE);
        if (!b.hasPhoto || photoShown) return;
        storage.bookingPhoto(b, new ApiCallback<StorageRepository.AuthorizedUrl>() {
            @Override
            public void onSuccess(StorageRepository.AuthorizedUrl photo) {
                if (!isAlive()) return;
                LazyHeaders.Builder headers = new LazyHeaders.Builder();
                for (Map.Entry<String, String> h : photo.headers.entrySet()) headers.addHeader(h.getKey(), h.getValue());
                Glide.with(BookingDetailActivity.this).load(new GlideUrl(photo.url, headers.build())).into(problemPhoto);
                photoShown = true;
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                photoLabel.setText("The customer's photo couldn't be loaded.");
            }
        });
    }

    /** Only the next steps set_booking_status() accepts for this status are offered. */
    private void showActions(Booking b) {
        primaryButton.setVisibility(View.GONE);
        secondaryButton.setVisibility(View.GONE);
        banner.setVisibility(View.GONE);
        String amount = Formats.money(b.total());

        switch (b.status) {
            case Booking.REQUESTED:
                banner(b.customer + " wants " + b.service + " on " + b.dateText() + ". Accept or decline the request.",
                        R.color.orange, R.color.soft_orange);
                primary("Accept booking", () -> move(b, Booking.ACCEPTED));
                secondary("Decline", () -> confirm("Decline request",
                        "Decline this request from " + b.customer + "? They will be asked to choose someone else.",
                        "Decline", () -> move(b, Booking.DECLINED)));
                break;
            case Booking.ACCEPTED:
                banner("You accepted this job. Let " + b.customer + " know when you set off.", R.color.blue, R.color.soft_blue);
                primary("I'm on the way", () -> move(b, Booking.ON_THE_WAY));
                secondary("Cancel job", () -> confirmCancel(b));
                break;
            case Booking.ON_THE_WAY:
                primary("I have arrived", () -> move(b, Booking.ARRIVED));
                secondary("Cancel job", () -> confirmCancel(b));
                break;
            case Booking.ARRIVED:
                primary("Start work", () -> move(b, Booking.WORKING));
                break;
            case Booking.WORKING:
                primary("Mark as completed", () -> confirm("Job completed",
                        "Is all the work done? " + b.customer + " will then be asked to pay " + amount + ".",
                        "Yes, completed", () -> move(b, Booking.COMPLETED)));
                break;
            case Booking.COMPLETED:
                if (b.isPaid()) {
                    banner(amount + " received" + (b.paymentMethod.isEmpty() ? "" : " by " + b.paymentMethod) + ". Job closed.",
                            R.color.bright_green, R.color.soft_green);
                } else if (b.isPaymentSubmitted()) {
                    banner(b.customer + " says " + amount + " was paid by " + b.paymentMethod
                                    + (b.paymentRef.isEmpty() ? "" : " (UPI ref " + b.paymentRef + ")")
                                    + ". Check before you confirm.", R.color.orange, R.color.soft_orange);
                    primary("Yes, " + amount + " received", () -> pay(b, true));
                    secondary("Not received", () -> confirm("Not received",
                            b.customer + " will be asked to pay again.", "Not received", () -> pay(b, false)));
                } else {
                    banner("Waiting for " + b.customer + " to pay " + amount + ".", R.color.orange, R.color.soft_orange);
                    primary("Received " + amount + " in cash", () -> confirm("Cash received",
                            "Did you receive " + amount + " in cash? This can't be changed later.",
                            "Yes, received", () -> pay(b, true)));
                }
                break;
            case Booking.DECLINED:
                banner("You declined this request.", R.color.red, R.color.soft_red);
                break;
            case Booking.CANCELLED:
                banner("user".equals(b.cancelledBy) ? b.customer + " cancelled this booking." : "You cancelled this job.",
                        R.color.red, R.color.soft_red);
                break;
            default:
                break;
        }
    }

    private void confirmCancel(Booking b) {
        confirm("Cancel job", "Cancel this job? Please tell " + b.customer + " first.", "Yes, cancel",
                () -> move(b, Booking.CANCELLED));
    }

    private void banner(String text, @ColorRes int textColor, @ColorRes int background) {
        banner.setText(text);
        StatusStyle.tint(banner, textColor, background);
        banner.setVisibility(View.VISIBLE);
    }

    private void primary(String text, Runnable action) {
        primaryButton.setText(text);
        primaryButton.setOnClickListener(v -> action.run());
        primaryButton.setEnabled(!busy);
        primaryButton.setVisibility(View.VISIBLE);
    }

    private void secondary(String text, Runnable action) {
        secondaryButton.setText(text);
        secondaryButton.setOnClickListener(v -> action.run());
        secondaryButton.setEnabled(!busy);
        secondaryButton.setVisibility(View.VISIBLE);
    }

    private void move(Booking b, String newStatus) {
        setBusy(true);
        bookings.updateStatus(b, newStatus, resultCallback("Booking " + Booking.statusLabel(newStatus).toLowerCase()));
    }

    private void pay(Booking b, boolean received) {
        setBusy(true);
        bookings.confirmPayment(b, received, resultCallback(received ? "Payment confirmed" : "Customer will be asked to pay again"));
    }

    private ApiCallback<Booking> resultCallback(String successMessage) {
        return new ApiCallback<Booking>() {
            @Override
            public void onSuccess(Booking updated) {
                if (!isAlive()) return;
                setBusy(false);
                render(updated);
                showMessage(successMessage);
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                setBusy(false);
                showError(error);
                // The booking may have changed meanwhile (e.g. cancelled by the customer): show its real state.
                load();
            }
        };
    }

    private void setBusy(boolean value) {
        busy = value;
        setLoading(value);
        primaryButton.setEnabled(!value);
        secondaryButton.setEnabled(!value);
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            showMessage("No app on this phone can open this.");
        }
    }
}
