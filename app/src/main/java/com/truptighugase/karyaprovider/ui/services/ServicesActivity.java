package com.truptighugase.karyaprovider.ui.services;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.truptighugase.karyaprovider.R;
import com.truptighugase.karyaprovider.data.ApiCallback;
import com.truptighugase.karyaprovider.data.ApiError;
import com.truptighugase.karyaprovider.data.repository.ServiceRepository;
import com.truptighugase.karyaprovider.model.ProviderService;
import com.truptighugase.karyaprovider.ui.common.BaseActivity;
import com.truptighugase.karyaprovider.ui.common.EmptyState;

import java.util.List;

/** The provider's services (their rows in public.providers). */
public class ServicesActivity extends BaseActivity {

    private final ServiceRepository services = new ServiceRepository();
    private ServiceAdapter adapter;
    private SwipeRefreshLayout swipeRefresh;
    private EmptyState emptyState;
    private RecyclerView list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_services);
        setupToolbar(getString(R.string.my_services), true);

        emptyState = new EmptyState(this);
        swipeRefresh = findViewById(R.id.swipeRefresh);
        swipeRefresh.setColorSchemeResources(R.color.deep_green, R.color.orange);
        swipeRefresh.setOnRefreshListener(this::load);

        list = findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ServiceAdapter(new ServiceAdapter.Listener() {
            @Override
            public void onOpen(ProviderService service) {
                startActivity(new Intent(ServicesActivity.this, ServiceEditActivity.class)
                        .putExtra(ServiceEditActivity.EXTRA_SERVICE, service));
            }

            @Override
            public void onAvailabilityChanged(ProviderService service, boolean available) {
                changeAvailability(service, available);
            }
        });
        list.setAdapter(adapter);

        findViewById(R.id.addButton).setOnClickListener(v -> openNew());
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void openNew() {
        startActivity(new Intent(this, ServiceEditActivity.class));
    }

    private void load() {
        setLoading(true);
        services.getMyServices(new ApiCallback<List<ProviderService>>() {
            @Override
            public void onSuccess(List<ProviderService> result) {
                if (!isAlive()) return;
                setLoading(false);
                swipeRefresh.setRefreshing(false);
                adapter.submit(result);
                list.setVisibility(result.isEmpty() ? View.GONE : View.VISIBLE);
                if (result.isEmpty()) {
                    emptyState.show(getString(R.string.no_services_title), getString(R.string.no_services_message),
                            getString(R.string.add_service), ServicesActivity.this::openNew);
                } else {
                    emptyState.hide();
                }
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                setLoading(false);
                swipeRefresh.setRefreshing(false);
                if (error.isSessionExpired()) {
                    showError(error);
                    return;
                }
                if (adapter.getItemCount() == 0) {
                    list.setVisibility(View.GONE);
                    emptyState.show("Couldn't load your services", error.getMessage(), getString(R.string.retry),
                            ServicesActivity.this::load);
                } else {
                    showError(error, ServicesActivity.this::load);
                }
            }
        });
    }

    private void changeAvailability(ProviderService service, boolean available) {
        setLoading(true);
        services.setAvailable(service.id, available, new ApiCallback<ProviderService>() {
            @Override
            public void onSuccess(ProviderService updated) {
                if (!isAlive()) return;
                setLoading(false);
                adapter.update(updated);
                showMessage(updated.available ? "Customers can book " + updated.service + " again"
                        : updated.service + " is hidden from customers");
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                setLoading(false);
                adapter.update(service); // put the switch back
                showError(error);
            }
        });
    }
}
