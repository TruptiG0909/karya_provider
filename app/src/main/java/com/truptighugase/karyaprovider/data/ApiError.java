package com.truptighugase.karyaprovider.data;

import androidx.annotation.NonNull;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/**
 * A failed Supabase call, with a message that can be shown to the user as is.
 * Auth (GoTrue) answers errors with "msg"/"error_code", PostgREST and Storage with "message"/"code".
 */
public class ApiError extends Exception {

    public enum Kind {
        /** No connection, timeout, DNS failure. */
        NETWORK,
        /** The login is gone or could not be renewed: the user must log in again. */
        SESSION_EXPIRED,
        /** Wrong credentials, missing permission, or a row-level security refusal. */
        AUTH,
        /** The account is not a provider account. */
        WRONG_ROLE,
        /** The data was refused (duplicate, failed check, rule in a database function). */
        VALIDATION,
        /** Supabase had a problem (5xx). */
        SERVER,
        /** The server answered something that could not be read. */
        PARSE,
        /** SUPABASE_URL / SUPABASE_ANON_KEY are missing from local.properties. */
        CONFIG
    }

    public static final String MSG_NETWORK = "Can't reach the server. Check your internet connection and try again.";
    public static final String MSG_SESSION = "Your session has expired. Please log in again.";

    private final Kind kind;
    private final int httpCode;
    private final String code;

    public ApiError(@NonNull Kind kind, @NonNull String message) {
        this(kind, message, 0, "");
    }

    public ApiError(@NonNull Kind kind, @NonNull String message, int httpCode, @NonNull String code) {
        super(message);
        this.kind = kind;
        this.httpCode = httpCode;
        this.code = code;
    }

    @NonNull
    public Kind getKind() {
        return kind;
    }

    public int getHttpCode() {
        return httpCode;
    }

    /** The error code Supabase sent (e.g. "23505", "P0001", "invalid_credentials"), or "". */
    @NonNull
    public String getCode() {
        return code;
    }

    public boolean isSessionExpired() {
        return kind == Kind.SESSION_EXPIRED;
    }

    public static ApiError network() {
        return new ApiError(Kind.NETWORK, MSG_NETWORK);
    }

    public static ApiError sessionExpired() {
        return new ApiError(Kind.SESSION_EXPIRED, MSG_SESSION, 401, "");
    }

    public static ApiError parse() {
        return new ApiError(Kind.PARSE, "The server sent an unexpected response. Please try again.");
    }

    public static ApiError config() {
        return new ApiError(Kind.CONFIG,
                "Supabase isn't configured. Add SUPABASE_URL and SUPABASE_ANON_KEY to local.properties and rebuild.");
    }

    /** Turns an unsuccessful HTTP response into a readable error. */
    @NonNull
    public static ApiError fromResponse(int httpCode, String body) {
        String message = "";
        String code = "";
        String details = "";
        try {
            JSONObject json = new JSONObject(body == null ? "" : body);
            message = firstNonEmpty(json.optString("msg"), json.optString("message"),
                    json.optString("error_description"), json.optString("error"));
            code = firstNonEmpty(json.optString("error_code"), json.optString("code"));
            details = json.optString("details");
        } catch (JSONException ignored) {
            // Not JSON (e.g. a proxy error page): fall through to the generic messages.
        }
        String all = (message + " " + details).toLowerCase(Locale.ROOT);

        // ---- Auth ----
        if (code.equals("invalid_credentials") || all.contains("invalid login credentials")) {
            return new ApiError(Kind.AUTH, "Incorrect email or password.", httpCode, code);
        }
        if (code.equals("email_not_confirmed") || all.contains("email not confirmed")) {
            return new ApiError(Kind.AUTH, "Please confirm your email first. Check your inbox for the link.", httpCode, code);
        }
        if (code.equals("user_already_exists") || code.equals("email_exists") || all.contains("already registered")) {
            return new ApiError(Kind.VALIDATION, "An account with this email already exists. Please log in instead.", httpCode, code);
        }
        if (all.contains("database error saving new user")) {
            // The profiles trigger refused the row; the only unique column it fills is the username.
            return new ApiError(Kind.VALIDATION, "Couldn't create the account. That username may already be taken.", httpCode, code);
        }
        if (code.equals("refresh_token_not_found") || code.equals("session_not_found")
                || code.equals("refresh_token_already_used") || all.contains("jwt expired")) {
            return new ApiError(Kind.SESSION_EXPIRED, MSG_SESSION, httpCode, code);
        }
        if (code.equals("otp_expired") || all.contains("token has expired or is invalid")) {
            return new ApiError(Kind.VALIDATION, "That code is wrong or has expired. Check the latest email, or send a new code.", httpCode, code);
        }
        if (code.equals("same_password") || all.contains("should be different from the old password")) {
            return new ApiError(Kind.VALIDATION, "Choose a password different from your old one.", httpCode, code);
        }
        if (code.equals("weak_password")) {
            return new ApiError(Kind.VALIDATION, "This password is too weak. Use at least 8 characters with letters and numbers.", httpCode, code);
        }
        if (httpCode == 429 || code.startsWith("over_")) {
            return new ApiError(Kind.VALIDATION, "Too many attempts. Please wait a minute and try again.", httpCode, code);
        }

        // ---- Database (PostgREST) ----
        switch (code) {
            case "23505":
                if (all.contains("providers_user_id_service_id_key")) {
                    return new ApiError(Kind.VALIDATION,
                            "You already offer this service. Edit it from My Services instead.", httpCode, code);
                }
                return new ApiError(Kind.VALIDATION, "This already exists.", httpCode, code);
            case "23514":
                if (all.contains("mobileno")) {
                    return new ApiError(Kind.VALIDATION, "Enter a valid 10-digit mobile number.", httpCode, code);
                }
                if (all.contains("price")) {
                    return new ApiError(Kind.VALIDATION, "Enter a price between ₹1 and ₹9,99,999.", httpCode, code);
                }
                return new ApiError(Kind.VALIDATION, "Some details are not valid. Please check them and try again.", httpCode, code);
            case "42501":
                return new ApiError(Kind.AUTH, "You don't have permission to do this.", httpCode, code);
            case "P0001":
                // Raised by the booking functions with a message meant for the user.
                return new ApiError(Kind.VALIDATION, message.isEmpty() ? "This action isn't allowed." : message, httpCode, code);
            default:
                break;
        }
        if (code.startsWith("PGRST20")) {
            return new ApiError(Kind.SERVER, "The database is missing a table or function this app needs.", httpCode, code);
        }

        if (httpCode >= 500) {
            return new ApiError(Kind.SERVER, "The server had a problem. Please try again in a moment.", httpCode, code);
        }
        if (httpCode == 401 || httpCode == 403) {
            return new ApiError(Kind.AUTH, message.isEmpty() ? "You don't have permission to do this." : message, httpCode, code);
        }
        return new ApiError(httpCode == 400 || httpCode == 409 || httpCode == 422 ? Kind.VALIDATION : Kind.SERVER,
                message.isEmpty() ? "Something went wrong (HTTP " + httpCode + "). Please try again." : message,
                httpCode, code);
    }

    private static String firstNonEmpty(String... values) {
        for (String v : values) {
            if (v != null && !v.isEmpty() && !v.equals("null")) return v;
        }
        return "";
    }
}
