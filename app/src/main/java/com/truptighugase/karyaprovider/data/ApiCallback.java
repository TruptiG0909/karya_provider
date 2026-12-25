package com.truptighugase.karyaprovider.data;

/**
 * Result of an asynchronous Supabase call. Both methods are always delivered on the Android main thread.
 */
public interface ApiCallback<T> {

    void onSuccess(T result);

    void onError(ApiError error);
}
