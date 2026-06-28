package com.recommendfood.batch.config;

public final class YoutubeQuotaTracker {

    public static final int SEARCH_LIST_COST = 100;
    public static final int VIDEOS_LIST_COST = 1;

    private final int limitUnits;
    private int usedUnits;

    public YoutubeQuotaTracker(int limitUnits) {
        this.limitUnits = limitUnits;
    }

    public boolean canSpend(int units) {
        return usedUnits + units <= limitUnits;
    }

    public void spend(int units) {
        if (!canSpend(units)) {
            throw new IllegalStateException("YouTube quota limit exceeded. limit=" + limitUnits + ", used=" + usedUnits);
        }
        usedUnits += units;
    }

    public int usedUnits() {
        return usedUnits;
    }
}
