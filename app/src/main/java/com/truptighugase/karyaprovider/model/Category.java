package com.truptighugase.karyaprovider.model;

import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * A kind of service customers can book. There is no categories table in Supabase: the Karya Consumer app
 * keeps this list in code (comman/Catalog.java). The ids are saved in providers.service_id and the titles in
 * providers.service, and must stay exactly the same as in the consumer app, or customers won't find the service.
 */
public final class Category {

    public final String id;
    public final String title;
    public final String emoji;
    /** The usual price in rupees, shown as a hint. */
    public final int usualPrice;

    private Category(String id, String title, String emoji, int usualPrice) {
        this.id = id;
        this.title = title;
        this.emoji = emoji;
        this.usualPrice = usualPrice;
    }

    public static final List<Category> ALL = Collections.unmodifiableList(Arrays.asList(
            new Category("plumbing", "Plumbing", "🔧", 299),
            new Category("electrician", "Electrician", "💡", 249),
            new Category("cleaning", "Home Cleaning", "🧹", 599),
            new Category("carpenter", "Carpenter", "🪚", 349),
            new Category("painting", "Painting", "🎨", 899),
            new Category("gardening", "Gardening", "🪴", 299),
            new Category("pest", "Pest Control", "🐜", 799),
            new Category("security", "Security Guard", "💂", 999),
            new Category("decoration", "Decoration", "🎉", 1499),
            new Category("ac", "AC Repair", "❄️", 449),
            new Category("fridge", "Fridge Repair", "🧊", 399),
            new Category("washing", "Washing Machine Repair", "🌀", 399),
            new Category("cctv", "CCTV Installation", "📹", 699),
            new Category("tank", "Water Tank Cleaning", "💧", 499),
            new Category("shifting", "Home Shifting", "🚚", 2499),
            new Category("carwash", "Car Washing", "🚗", 349),
            new Category("beauty", "Beauty Service", "💇", 499),
            new Category("laundry", "Laundry", "👕", 199),
            new Category("locksmith", "Locksmith", "🔑", 399)
    ));

    @Nullable
    public static Category find(String id) {
        for (Category c : ALL) if (c.id.equals(id)) return c;
        return null;
    }

    /** What the category picker shows. */
    public String label() {
        return emoji + "  " + title;
    }

    @Override
    public String toString() {
        return label();
    }
}
