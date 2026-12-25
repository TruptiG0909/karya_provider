package com.truptighugase.karyaprovider;

import android.app.Application;

import com.truptighugase.karyaprovider.data.SupabaseClient;

/** Initialises the single Supabase client when the app process starts. */
public class KaryaProviderApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        SupabaseClient.init(this);
    }
}
