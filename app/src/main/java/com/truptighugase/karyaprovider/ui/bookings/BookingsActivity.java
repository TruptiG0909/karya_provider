package com.truptighugase.karyaprovider.ui.bookings;

import android.os.Bundle;
import android.view.View;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.chip.ChipGroup;
import com.truptighugase.karyaprovider.R;
import com.truptighugase.karyaprovider.data.ApiCallback;
import com.truptighugase.karyaprovider.data.ApiError;
import com.truptighugase.karyaprovider.data.repository.BookingRepository;
import com.truptighugase.karyaprovider.model.Booking;
import com.truptighugase.karyaprovider.ui.common.BaseActivity;
import com.truptighugase.karyaprovider.ui.common.EmptyState;

import java.util.ArrayList;
import java.util.List;

/** All bookings of the logged-in provider, filtered by status. */
public class BookingsActivity extends BaseActivity {

    public static final String EXTRA_FILTER = "filter";
    public static final String FILTER_ALL = "all";
    public static final String FILTER_PENDING = "pending";
    public static final String FILTER_ACTIVE = "active";
    public static final String FILTER_COMPLETED = "completed";
    public static final String FILTER_CLOSED = "closed";

    private final BookingRepository bookings = new BookingRepository();
    private final List<Booking> all = new ArrayList<>();
    private BookingAdapter adapter;
    private SwipeRefreshLayout swipeRefresh;
    private EmptyState emptyState;
    private RecyclerView list;
    private ChipGroup filterGroup;
    private boolean loadedOnce;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_bookings);
        setupToolbar(getString(R.string.bookings), true);

        emptyState = new EmptyState(this);
        swipeRefresh = findViewById(R.id.swipeRefresh);
        swipeRefresh.setColorSchemeResources(R.color.deep_green, R.color.orange);
        swipeRefresh.setOnRefreshListener(this::load);

        list = findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new BookingAdapter(b -> startActivity(BookingDetailActivity.intent(this, b.id)));
        list.setAdapter(adapter);

        filterGroup = findViewById(R.id.filterGroup);
        if (savedInstanceState == null) selectFilter(getIntent().getStringExtra(EXTRA_FILTER));
        filterGroup.setOnCheckedStateChangeListener((group, ids) -> show());
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void selectFilter(String filter) {
        if (filter == null) return;
        switch (filter) {
            case FILTER_PENDING:
                filterGroup.check(R.id.filterPending);
                break;
            case FILTER_ACTIVE:
                filterGroup.check(R.id.filterActive);
                break;
            case FILTER_COMPLETED:
                filterGroup.check(R.id.filterCompleted);
                break;
            case FILTER_CLOSED:
                filterGroup.check(R.id.filterClosed);
                break;
            default:
                filterGroup.check(R.id.filterAll);
        }
    }

    private void load() {
        setLoading(true);
        bookings.getMyBookings(new ApiCallback<List<Booking>>() {
            @Override
            public void onSuccess(List<Booking> result) {
                if (!isAlive()) return;
                setLoading(false);
                swipeRefresh.setRefreshing(false);
                loadedOnce = true;
                all.clear();
                all.addAll(result);
                show();
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                setLoading(false);
                swipeRefresh.setRefreshing(false);
                if (error.isSessionExpired()) {
                    showError(error);
                } else if (!loadedOnce) {
                    list.setVisibility(View.GONE);
                    emptyState.show("Couldn't load your bookings", error.getMessage(), getString(R.string.retry),
                            BookingsActivity.this::load);
                } else {
                    showError(error, BookingsActivity.this::load);
                }
            }
        });
    }

    private void show() {
        if (!loadedOnce) return;
        int checked = filterGroup.getCheckedChipId();
        List<Booking> shown = new ArrayList<>();
        for (Booking b : all) {
            if (checked == R.id.filterPending && !b.isPending()) continue;
            if (checked == R.id.filterActive && !b.isInProgress()) continue;
            if (checked == R.id.filterCompleted && !b.isCompleted()) continue;
            if (checked == R.id.filterClosed && !b.isClosed()) continue;
            shown.add(b);
        }
        adapter.submit(shown);
        list.setVisibility(shown.isEmpty() ? View.GONE : View.VISIBLE);
        if (shown.isEmpty()) {
            emptyState.show(getString(R.string.no_bookings_title), getString(R.string.no_bookings_message), null, null);
        } else {
            emptyState.hide();
        }
    }
}
