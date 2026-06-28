package com.recommendfood.batch.service;

public record MukbangCollectionResult(
        int selectedFoods,
        int upsertedVideos,
        int usedQuotaUnits
) {
}
