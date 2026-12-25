package com.truptighugase.karyaprovider.ui.common;

import android.content.res.ColorStateList;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.core.content.ContextCompat;

import com.truptighugase.karyaprovider.R;
import com.truptighugase.karyaprovider.model.Booking;

/** Colours of the booking status badges and banners, the same everywhere in the app. */
public final class StatusStyle {

    private StatusStyle() {
    }

    public static void applyPill(TextView pill, String status) {
        pill.setText(Booking.statusLabel(status));
        tint(pill, textColor(status), backgroundColor(status));
    }

    public static void tint(TextView view, @ColorRes int text, @ColorRes int background) {
        view.setTextColor(ContextCompat.getColor(view.getContext(), text));
        view.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(view.getContext(), background)));
    }

    @ColorRes
    private static int textColor(String status) {
        switch (status) {
            case Booking.REQUESTED:
                return R.color.orange;
            case Booking.COMPLETED:
                return R.color.bright_green;
            case Booking.DECLINED:
            case Booking.CANCELLED:
                return R.color.red;
            default:
                return R.color.blue;
        }
    }

    @ColorRes
    private static int backgroundColor(String status) {
        switch (status) {
            case Booking.REQUESTED:
                return R.color.soft_orange;
            case Booking.COMPLETED:
                return R.color.soft_green;
            case Booking.DECLINED:
            case Booking.CANCELLED:
                return R.color.soft_red;
            default:
                return R.color.soft_blue;
        }
    }
}
