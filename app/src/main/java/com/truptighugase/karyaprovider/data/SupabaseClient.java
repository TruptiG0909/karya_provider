package com.truptighugase.karyaprovider.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.truptighugase.karyaprovider.BuildConfig;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * The single place that talks HTTP to Supabase (Auth, PostgREST and Storage).
 * <p>
 * Every request carries the anon key as "apikey" and, for logged-in calls, the user's access token as the
 * Bearer token, so Row Level Security always applies. The service-role key is never used.
 * Work runs on a background executor; results are posted to the main thread.
 */
public final class SupabaseClient {

    public static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    public static final MediaType JPEG = MediaType.get("image/jpeg");

    public static final String AUTH = "/auth/v1/";
    public static final String REST = "/rest/v1/";
    public static final String RPC = "/rest/v1/rpc/";
    public static final String STORAGE = "/storage/v1/object/";

    /** Work done on the background thread; may chain several synchronous calls. */
    public interface Task<T> {
        T run() throws ApiError, IOException, JSONException;
    }

    private static volatile SupabaseClient instance;

    private final OkHttpClient http;
    private final ExecutorService executor = Executors.newFixedThreadPool(4);
    private final Handler mainThread = new Handler(Looper.getMainLooper());
    private final SessionManager session;
    private final String baseUrl;
    private final String anonKey;

    private SupabaseClient(Context context) {
        session = new SessionManager(context);
        baseUrl = BuildConfig.SUPABASE_URL;
        anonKey = BuildConfig.SUPABASE_ANON_KEY;
        http = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build();
    }

    public static void init(Context context) {
        if (instance == null) {
            synchronized (SupabaseClient.class) {
                if (instance == null) instance = new SupabaseClient(context.getApplicationContext());
            }
        }
    }

    @NonNull
    public static SupabaseClient get() {
        SupabaseClient c = instance;
        if (c == null) throw new IllegalStateException("SupabaseClient.init() was not called (see KaryaProviderApp)");
        return c;
    }

    public SessionManager session() {
        return session;
    }

    public String baseUrl() {
        return baseUrl;
    }

    public String anonKey() {
        return anonKey;
    }

    public boolean isConfigured() {
        return !baseUrl.isEmpty() && !anonKey.isEmpty();
    }

    // ------------------------------------------------------------------ async plumbing

    /** Runs task in the background and delivers its result or error on the main thread. */
    public <T> void runAsync(@NonNull Task<T> task, @NonNull ApiCallback<T> callback) {
        executor.execute(() -> {
            try {
                if (!isConfigured()) throw ApiError.config();
                T result = task.run();
                mainThread.post(() -> callback.onSuccess(result));
            } catch (ApiError e) {
                if (e.isSessionExpired()) session.clear();
                mainThread.post(() -> callback.onError(e));
            } catch (IOException e) {
                mainThread.post(() -> callback.onError(ApiError.network()));
            } catch (JSONException e) {
                mainThread.post(() -> callback.onError(ApiError.parse()));
            } catch (RuntimeException e) {
                mainThread.post(() -> callback.onError(new ApiError(ApiError.Kind.PARSE,
                        "Something went wrong. Please try again.")));
            }
        });
    }

    // ------------------------------------------------------------------ synchronous calls (background thread only)

    /** A request to Supabase, relative to the project URL. */
    public static final class Call {
        final String method;
        final String path;
        @Nullable
        final RequestBody body;
        final boolean authenticated;
        final Map<String, String> headers = new LinkedHashMap<>();

        private Call(String method, String path, @Nullable RequestBody body, boolean authenticated) {
            this.method = method;
            this.path = path;
            this.body = body;
            this.authenticated = authenticated;
        }

        /** A call made with the logged-in user's token (RLS sees auth.uid()). */
        public static Call user(String method, String path, @Nullable RequestBody body) {
            return new Call(method, path, body, true);
        }

        /** A call made with only the anon key (login, signup). */
        public static Call anon(String method, String path, @Nullable RequestBody body) {
            return new Call(method, path, body, false);
        }

        public Call header(String name, String value) {
            headers.put(name, value);
            return this;
        }

        /** PostgREST: answer with the changed rows. */
        public Call returnRows() {
            return header("Prefer", "return=representation");
        }
    }

    public static RequestBody json(JSONObject body) {
        return RequestBody.create(body.toString(), JSON);
    }

    /** Sends the call and returns the response text. Throws ApiError for any non-2xx answer. */
    @NonNull
    public String execute(@NonNull Call call) throws ApiError, IOException {
        String token = call.authenticated ? session.validAccessToken(this) : null;
        try (Response response = http.newCall(build(call, token)).execute()) {
            if (response.code() == 401 && call.authenticated) {
                // The token was revoked or expired early: renew once and try again.
                response.close();
                String renewed = session.refreshAfterRejection(this, token);
                try (Response retry = http.newCall(build(call, renewed)).execute()) {
                    return read(retry);
                }
            }
            return read(response);
        }
    }

    @NonNull
    public JSONObject executeObject(@NonNull Call call) throws ApiError, IOException, JSONException {
        String text = execute(call).trim();
        if (text.isEmpty() || text.equals("null")) return new JSONObject();
        return new JSONObject(text);
    }

    @NonNull
    public JSONArray executeArray(@NonNull Call call) throws ApiError, IOException, JSONException {
        String text = execute(call).trim();
        if (text.isEmpty()) return new JSONArray();
        return new JSONArray(text);
    }

    /** Used by SessionManager; deliberately never authenticated, to avoid a refresh loop. */
    JSONObject authTokenRefresh(JSONObject body) throws ApiError, IOException {
        try {
            return executeObject(Call.anon("POST", AUTH + "token?grant_type=refresh_token", json(body)));
        } catch (JSONException e) {
            throw ApiError.parse();
        }
    }

    /** Headers needed to download a private Storage object directly (e.g. with Glide). Background thread only. */
    @NonNull
    public Map<String, String> authHeaders() throws ApiError, IOException {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("apikey", anonKey);
        h.put("Authorization", "Bearer " + session.validAccessToken(this));
        return h;
    }

    private Request build(Call call, @Nullable String token) {
        Request.Builder b = new Request.Builder()
                .url(baseUrl + call.path)
                .header("apikey", anonKey)
                .header("Authorization", "Bearer " + (token == null ? anonKey : token));
        for (Map.Entry<String, String> h : call.headers.entrySet()) b.header(h.getKey(), h.getValue());
        RequestBody body = call.body;
        if (body == null && (call.method.equals("POST") || call.method.equals("PATCH") || call.method.equals("PUT"))) {
            body = RequestBody.create("{}", JSON);
        }
        return b.method(call.method, body).build();
    }

    private static String read(Response response) throws ApiError, IOException {
        ResponseBody body = response.body();
        String text = body == null ? "" : body.string();
        if (!response.isSuccessful()) throw ApiError.fromResponse(response.code(), text);
        return text;
    }
}
