package com.truptighugase.karyaprovider.model;

import java.util.ArrayList;
import java.util.List;

/** The numbers on the dashboard, counted from the provider's real rows in Supabase. */
public class DashboardStats {

    public int totalServices;
    public int activeServices;
    public int totalBookings;
    public int pending;
    /** accepted, on_the_way, arrived or working. */
    public int accepted;
    public int completed;
    /** Completed bookings where the customer says they paid and the provider hasn't confirmed. */
    public int paymentsToConfirm;
    public List<Booking> recent = new ArrayList<>();

    public static DashboardStats from(List<ProviderService> services, List<Booking> bookings, int recentCount) {
        DashboardStats s = new DashboardStats();
        s.totalServices = services.size();
        for (ProviderService service : services) if (service.available) s.activeServices++;
        s.totalBookings = bookings.size();
        for (Booking b : bookings) {
            if (b.isPending()) s.pending++;
            else if (b.isInProgress()) s.accepted++;
            else if (b.isCompleted()) {
                s.completed++;
                if (b.isPaymentSubmitted()) s.paymentsToConfirm++;
            }
        }
        // bookings arrive newest first
        for (int i = 0; i < bookings.size() && i < recentCount; i++) s.recent.add(bookings.get(i));
        return s;
    }
}
