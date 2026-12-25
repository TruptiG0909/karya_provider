package com.truptighugase.karyaprovider.model;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.Serializable;

/**
 * A service offered by a provider: a row of public.providers (this is what customers browse and book).
 * One provider may offer each category once (unique user_id + service_id).
 */
public class ProviderService implements Serializable {

    /** 0 for a service that isn't saved yet. */
    public long id;
    public String userId = "";
    /** Category id, e.g. "plumbing". */
    public String serviceId = "";
    /** Category title, e.g. "Plumbing". */
    public String service = "";
    /** The name customers see for the professional. */
    public String name = "";
    /** 10 digits. */
    public String mobileno = "";
    /** Whole rupees, 1 to 999999. */
    public int price;
    public String location = "";
    public String experience = "";
    public String hours = "";
    public String languages = "";
    public String about = "";
    /** Storage path inside the "service-photos" bucket ("<user id>/<file>.jpg"), or "". */
    public String poster = "";
    /** false hides the service from customers without deleting it. */
    public boolean available = true;
    public double rating;
    public int reviews;
    public int jobs;

    public static ProviderService fromJson(JSONObject o) {
        ProviderService s = new ProviderService();
        s.id = o.optLong("id");
        s.userId = o.optString("user_id");
        s.serviceId = o.optString("service_id");
        s.service = o.optString("service");
        s.name = o.optString("name");
        s.mobileno = o.optString("mobileno");
        s.price = o.optInt("price");
        s.location = o.optString("location");
        s.experience = o.optString("experience");
        s.hours = o.optString("hours");
        s.languages = o.optString("languages");
        s.about = o.optString("about");
        s.poster = o.optString("poster");
        s.available = o.optBoolean("available", true);
        s.rating = o.optDouble("rating", 0);
        s.reviews = o.optInt("reviews");
        s.jobs = o.optInt("jobs");
        return s;
    }

    /**
     * Only the columns the app may write (see the column grants). user_id is filled in by the database
     * (default auth.uid()); rating, reviews and jobs are kept by the database functions.
     */
    public JSONObject toWriteJson() throws JSONException {
        return new JSONObject()
                .put("service_id", serviceId)
                .put("service", service)
                .put("name", name)
                .put("mobileno", mobileno)
                .put("price", price)
                .put("location", location)
                .put("experience", experience)
                .put("hours", hours)
                .put("languages", languages)
                .put("about", about)
                .put("poster", poster)
                .put("available", available);
    }

    public boolean isNew() {
        return id == 0;
    }

    public boolean hasPoster() {
        return poster != null && !poster.isEmpty();
    }
}
