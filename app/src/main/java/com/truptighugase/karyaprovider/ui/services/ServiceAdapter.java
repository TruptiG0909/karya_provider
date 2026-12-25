package com.truptighugase.karyaprovider.ui.services;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.truptighugase.karyaprovider.R;
import com.truptighugase.karyaprovider.data.repository.StorageRepository;
import com.truptighugase.karyaprovider.model.ProviderService;
import com.truptighugase.karyaprovider.util.Formats;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The provider's service cards (item_service.xml) with a switch to show or hide each one. */
public class ServiceAdapter extends RecyclerView.Adapter<ServiceAdapter.Holder> {

    public interface Listener {
        void onOpen(ProviderService service);

        void onAvailabilityChanged(ProviderService service, boolean available);
    }

    private final List<ProviderService> items = new ArrayList<>();
    private final Listener listener;
    private final StorageRepository storage = new StorageRepository();

    public ServiceAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<ProviderService> services) {
        items.clear();
        items.addAll(services);
        notifyDataSetChanged();
    }

    /** Replaces one row after it changed on the server. */
    public void update(ProviderService service) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id == service.id) {
                items.set(i, service);
                notifyItemChanged(i);
                return;
            }
        }
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_service, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        ProviderService s = items.get(position);
        h.title.setText(s.service);
        h.subtitle.setText(s.location.isEmpty() ? s.name : s.name + " · " + s.location);
        h.price.setText(Formats.money(s.price));
        h.stats.setText(s.reviews > 0
                ? String.format(Locale.ENGLISH, "★ %.1f (%d) · %d jobs done", s.rating, s.reviews, s.jobs)
                : s.jobs + " jobs done · no reviews yet");

        if (s.hasPoster()) {
            Glide.with(h.poster).load(storage.servicePhotoUrl(s.poster)).centerCrop().into(h.poster);
        } else {
            Glide.with(h.poster).clear(h.poster);
            h.poster.setImageResource(R.drawable.ic_image);
        }

        h.availableSwitch.setOnCheckedChangeListener(null);
        h.availableSwitch.setChecked(s.available);
        h.availableLabel.setText(s.available ? "Live" : "Hidden");
        h.availableSwitch.setOnCheckedChangeListener((button, checked) -> {
            h.availableLabel.setText(checked ? "Live" : "Hidden");
            listener.onAvailabilityChanged(s, checked);
        });
        h.itemView.setOnClickListener(v -> listener.onOpen(s));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ImageView poster;
        final TextView title, subtitle, price, stats, availableLabel;
        final MaterialSwitch availableSwitch;

        Holder(View v) {
            super(v);
            poster = v.findViewById(R.id.poster);
            title = v.findViewById(R.id.title);
            subtitle = v.findViewById(R.id.subtitle);
            price = v.findViewById(R.id.price);
            stats = v.findViewById(R.id.stats);
            availableLabel = v.findViewById(R.id.availableLabel);
            availableSwitch = v.findViewById(R.id.availableSwitch);
        }
    }
}
