package com.truptighugase.karyaprovider.ui.bookings;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.truptighugase.karyaprovider.R;
import com.truptighugase.karyaprovider.model.Booking;
import com.truptighugase.karyaprovider.ui.common.StatusStyle;
import com.truptighugase.karyaprovider.util.Formats;

import java.util.ArrayList;
import java.util.List;

/** Booking cards (item_booking.xml), used by the bookings list and the dashboard. */
public class BookingAdapter extends RecyclerView.Adapter<BookingAdapter.Holder> {

    public interface OnBookingClick {
        void onClick(Booking booking);
    }

    private final List<Booking> items = new ArrayList<>();
    private final OnBookingClick onClick;

    public BookingAdapter(OnBookingClick onClick) {
        this.onClick = onClick;
    }

    public void submit(List<Booking> bookings) {
        items.clear();
        items.addAll(bookings);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_booking, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Booking b = items.get(position);
        h.service.setText(b.service);
        h.customer.setText(b.customer);
        h.date.setText(b.dateText());
        h.code.setText(b.code());
        h.total.setText(Formats.money(b.total()));
        StatusStyle.applyPill(h.status, b.status);
        h.itemView.setOnClickListener(v -> onClick.onClick(b));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView service, status, customer, date, code, total;

        Holder(View v) {
            super(v);
            service = v.findViewById(R.id.service);
            status = v.findViewById(R.id.status);
            customer = v.findViewById(R.id.customer);
            date = v.findViewById(R.id.date);
            code = v.findViewById(R.id.code);
            total = v.findViewById(R.id.total);
        }
    }
}
