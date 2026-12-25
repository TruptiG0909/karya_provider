package com.truptighugase.karyaprovider.util;

import java.util.Locale;
import java.util.regex.Pattern;

/** Display formats and input checks shared by the screens. */
public final class Formats {

    public static final Pattern MOBILE = Pattern.compile("\\d{10}");
    /** Same rule as the consumer app's Edit Profile screen. */
    public static final Pattern UPI = Pattern.compile("[\\w.\\-]{2,}@[A-Za-z][A-Za-z0-9]+");
    public static final Pattern PRICE = Pattern.compile("0*[1-9]\\d{0,5}");
    public static final int MIN_PASSWORD = 8;

    private Formats() {
    }

    public static String money(int rupees) {
        return String.format(Locale.ENGLISH, "₹%,d", rupees);
    }
}
