package com.bbgboard.keyboard;

/** Results of the "Support bkey" purchases. Always called on the main thread. */
interface SupportBillingListener {
    int FAIL_UNAVAILABLE = 1;
    int FAIL_CANCELED = 2;
    int FAIL_ERROR = 3;

    /** One formatted price per key (null where a product could not be loaded). */
    void onPrices(String[] prices);

    /** The payment went through; index is the key that was bought. */
    void onPurchased(int index);

    void onFailed(int reason);
}
