package com.truptighugase.karyaprovider.ui.dashboard;

import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.truptighugase.karyaprovider.R;
import com.truptighugase.karyaprovider.data.ApiCallback;
import com.truptighugase.karyaprovider.data.ApiError;
import com.truptighugase.karyaprovider.data.repository.AuthRepository;
import com.truptighugase.karyaprovider.data.repository.BookingRepository;
import com.truptighugase.karyaprovider.data.repository.ProfileRepository;
import com.truptighugase.karyaprovider.model.DashboardStats;
import com.truptighugase.karyaprovider.model.Profile;
import com.truptighugase.karyaprovider.ui.bookings.BookingAdapter;
import com.truptighugase.karyaprovider.ui.bookings.BookingDetailActivity;
import com.truptighugase.karyaprovider.ui.bookings.BookingsActivity;
import com.truptighugase.karyaprovider.ui.common.BaseActivity;
import com.truptighugase.karyaprovider.ui.profile.ProfileActivity;
import com.truptighugase.karyaprovider.ui.services.ServiceEditActivity;
import com.truptighugase.karyaprovider.ui.services.ServicesActivity;

/** Home screen: live counts of the provider's services and bookings, plus the latest bookings. */
public class DashboardActivity extends BaseActivity {

    private final BookingRepository bookings = new BookingRepository();
    private final ProfileRepository profiles = new ProfileRepository();
    private final AuthRepository auth = new AuthRepository();

    private SwipeRefreshLayout swipeRefresh;
    private TextView greeting, paymentBanner, recentEmpty;
    private BookingAdapter recentAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard);
        setupToolbar(getString(R.string.dashboard), false);

        swipeRefresh = findViewById(R.id.swipeRefresh);
        greeting = findViewById(R.id.greeting);
        paymentBanner = findViewById(R.id.paymentBanner);
        recentEmpty = findViewById(R.id.recentEmpty);
        swipeRefresh.setColorSchemeResources(R.color.deep_green, R.color.orange);
        swipeRefresh.setOnRefreshListener(this::load);

        label(R.id.statActive, R.string.stat_active_services);
        label(R.id.statTotal, R.string.stat_total_bookings);
        label(R.id.statPending, R.string.stat_pending);
        label(R.id.statAccepted, R.string.stat_accepted);
        label(R.id.statCompleted, R.string.stat_completed);
        label(R.id.statPayments, R.string.stat_payments);

        findViewById(R.id.statActive).setOnClickListener(v -> startActivity(new Intent(this, ServicesActivity.class)));
        findViewById(R.id.statTotal).setOnClickListener(v -> openBookings(BookingsActivity.FILTER_ALL));
        findViewById(R.id.statPending).setOnClickListener(v -> openBookings(BookingsActivity.FILTER_PENDING));
        findViewById(R.id.statAccepted).setOnClickListener(v -> openBookings(BookingsActivity.FILTER_ACTIVE));
        findViewById(R.id.statCompleted).setOnClickListener(v -> openBookings(BookingsActivity.FILTER_COMPLETED));
        findViewById(R.id.statPayments).setOnClickListener(v -> openBookings(BookingsActivity.FILTER_COMPLETED));
        paymentBanner.setOnClickListener(v -> openBookings(BookingsActivity.FILTER_COMPLETED));

        findViewById(R.id.bookingsButton).setOnClickListener(v -> openBookings(BookingsActivity.FILTER_ALL));
        findViewById(R.id.seeAllButton).setOnClickListener(v -> openBookings(BookingsActivity.FILTER_ALL));
        findViewById(R.id.servicesButton).setOnClickListener(v -> startActivity(new Intent(this, ServicesActivity.class)));
        findViewById(R.id.addServiceButton).setOnClickListener(v -> startActivity(new Intent(this, ServiceEditActivity.class)));

        RecyclerView recent = findViewById(R.id.recentList);
        recent.setLayoutManager(new LinearLayoutManager(this));
        recentAdapter = new BookingAdapter(b -> startActivity(BookingDetailActivity.intent(this, b.id)));
        recent.setAdapter(recentAdapter);

        loadGreeting();
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void loadGreeting() {
        profiles.getMyProfile(new ApiCallback<Profile>() {
            @Override
            public void onSuccess(Profile profile) {
                if (!isAlive()) return;
                greeting.setText("Hello, " + profile.displayName() + " 👋");
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                greeting.setText("Hello 👋");
                if (error.isSessionExpired()) showError(error);
            }
        });
    }

    private void load() {
        setLoading(true);
        bookings.getDashboardStats(new ApiCallback<DashboardStats>() {
            @Override
            public void onSuccess(DashboardStats s) {
                if (!isAlive()) return;
                setLoading(false);
                swipeRefresh.setRefreshing(false);
                value(R.id.statActive, s.activeServices + (s.totalServices > s.activeServices ? " / " + s.totalServices : ""));
                value(R.id.statTotal, String.valueOf(s.totalBookings));
                value(R.id.statPending, String.valueOf(s.pending));
                value(R.id.statAccepted, String.valueOf(s.accepted));
                value(R.id.statCompleted, String.valueOf(s.completed));
                value(R.id.statPayments, String.valueOf(s.paymentsToConfirm));

                if (s.pending > 0) {
                    paymentBanner.setText(s.pending == 1 ? "1 new booking request is waiting for your reply"
                            : s.pending + " new booking requests are waiting for your reply");
                    paymentBanner.setOnClickListener(v -> openBookings(BookingsActivity.FILTER_PENDING));
                    paymentBanner.setVisibility(View.VISIBLE);
                } else if (s.paymentsToConfirm > 0) {
                    paymentBanner.setText(s.paymentsToConfirm == 1 ? "1 payment is waiting for your confirmation"
                            : s.paymentsToConfirm + " payments are waiting for your confirmation");
                    paymentBanner.setOnClickListener(v -> openBookings(BookingsActivity.FILTER_COMPLETED));
                    paymentBanner.setVisibility(View.VISIBLE);
                } else {
                    paymentBanner.setVisibility(View.GONE);
                }

                recentAdapter.submit(s.recent);
                recentEmpty.setVisibility(s.recent.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                setLoading(false);
                swipeRefresh.setRefreshing(false);
                showError(error, DashboardActivity.this::load);
            }
        });
    }

    private void openBookings(String filter) {
        startActivity(new Intent(this, BookingsActivity.class).putExtra(BookingsActivity.EXTRA_FILTER, filter));
    }

    private void label(@IdRes int stat, @StringRes int text) {
        ((TextView) findViewById(stat).findViewById(R.id.statLabel)).setText(text);
    }

    private void value(@IdRes int stat, String text) {
        ((TextView) findViewById(stat).findViewById(R.id.statValue)).setText(text);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_dashboard, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_profile) {
            startActivity(new Intent(this, ProfileActivity.class));
            return true;
        }
        if (item.getItemId() == R.id.action_logout) {
            confirm("Log out", "Log out of Karya Provider on this phone?", "Log out", this::logout);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void logout() {
        setLoading(true);
        auth.signOut(new ApiCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                goToLogin(null);
            }

            @Override
            public void onError(ApiError error) {
                goToLogin(null);
            }
        });
    }
}
