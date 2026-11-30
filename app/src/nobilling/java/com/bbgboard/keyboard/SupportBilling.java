package com.bbgboard.keyboard;

import android.app.Activity;

/**
 * Stand-in used by the builds that are not on Google Play (lite and full). It has no billing
 * library at all, so these builds contain nothing from Google's payment code.
 */
final class SupportBilling {
    static boolean isAvailable() {
        return false;
    }

    SupportBilling(Activity activity, SupportBillingListener listener) {
    }

    void connect() {
    }

    void buy(int index) {
    }

    void destroy() {
    }
}
