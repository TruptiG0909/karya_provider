package com.truptighugase.karyaprovider.ui.common;

import android.os.CountDownTimer;
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Keeps an "email me again" button disabled for a while after an email was sent, with the seconds left in its
 * label. Supabase limits how often auth emails can be sent; this stops users from hitting that limit by tapping.
 */
public final class Cooldown {

    public static final int EMAIL_SECONDS = 60;

    private final Button button;
    private final CharSequence label;
    @Nullable
    private CountDownTimer timer;

    public Cooldown(@NonNull Button button) {
        this.button = button;
        this.label = button.getText();
    }

    public void start(int seconds) {
        cancel();
        button.setEnabled(false);
        timer = new CountDownTimer(seconds * 1000L, 1000L) {
            @Override
            public void onTick(long millisLeft) {
                button.setText(label + " (" + ((millisLeft + 999) / 1000) + "s)");
            }

            @Override
            public void onFinish() {
                reset();
            }
        }.start();
    }

    public boolean isRunning() {
        return timer != null;
    }

    /** Stops the countdown and enables the button again. */
    public void reset() {
        cancel();
        button.setText(label);
        button.setEnabled(true);
    }

    /** Stops the countdown without touching the button (e.g. when the screen closes). */
    public void cancel() {
        if (timer != null) {
            timer.cancel();
            timer = null;
        }
    }
}
