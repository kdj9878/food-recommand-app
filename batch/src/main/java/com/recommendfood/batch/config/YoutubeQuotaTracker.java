package com.recommendfood.batch.config;

/**
 * 유튜브 API 쿼터 사용량을 추적하는 클래스.
 *
 * <p>이 클래스는 유튜브 API 사용량 제한을 관리하기 위해 사용된다.
 * API 호출 시 사용하는 쿼터 단위를 추적하며, 남은 쿼터가 충분한지 확인하는 기능을 제공한다.</p>
 */
public final class YoutubeQuotaTracker {

    /**
     * 유튜브 API의 search.list 메서드를 호출할 때 소모되는 쿼터 비용을 나타내는 상수.
     *
     * <p>유튜브 API를 사용할 때, 각 메서드는 호출 시 특정 quarter를 소모하며,
     * {@code SEARCH_LIST_COST}는 search.list 메서드 호출에 필요한 비용을 정의한다.</p>
     */
    public static final int SEARCH_LIST_COST = 100;
    /**
     * 유튜브 API의 videos.list 메서드를 호출할 때 소모되는 쿼터 비용을 나타내는 상수.
     *
     * <p>유튜브 API를 사용할 때, 각 메서드는 호출 시 특정 쿼터를 소모하며,
     * {@code VIDEOS_LIST_COST}는 videos.list 메서드 호출에 필요한 비용을 정의한다.</p>
     */
    public static final int VIDEOS_LIST_COST = 1;

    private final int limitUnits;
    private int usedUnits;

    /**
     * 한 번의 수집 작업에서 사용할 수 있는 YouTube API 할당량 추적기를 생성한다.
     *
     * @param limitUnits 실행 중 소비할 수 있는 최대 할당량 단위
     */
    public YoutubeQuotaTracker(int limitUnits) {
        this.limitUnits = limitUnits;
    }

    /**
     * 주어진 단위를 소진할 수 있는지 여부를 확인한다.
     *
     * <p>현재 사용된 단위와 요청된 단위의 합이 설정된 제한 단위 내에 있는지 검증한다.</p>
     *
     * @param units 확인할 쿼터 단위. 0보다 큰 값이어야 한다.
     * @return {@code true} - 소진할 수 있는 경우, {@code false} - 소진할 수 없는 경우.
     */
    public boolean canSpend(int units) {
        return usedUnits + units <= limitUnits;
    }

    /**
     * 주어진 단위만큼 쿼터를 소진한다.
     *
     * <p>만약 사용할 수 있는 남은 쿼터보다 요청된 단위가 많을 경우,
     * {@code IllegalStateException}을 발생시킨다.</p>
     *
     * @param units 소진할 쿼터 단위. 0보다 큰 값이어야 한다.
     * @throws IllegalStateException 요청된 단위가 남은 쿼터를 초과할 경우 발생.
     */
    public void spend(int units) {
        if (!canSpend(units)) {
            throw new IllegalStateException("YouTube quota limit exceeded. limit=" + limitUnits + ", used=" + usedUnits);
        }
        usedUnits += units;
    }

    /**
     * 현재까지 사용된 쿼터 단위를 반환한다.
     *
     * <p>유튜브 API 쿼터 제한을 관리할 때,
     * 이미 사용된 쿼터 단위를 확인하기 위해 호출한다.</p>
     *
     * @return 현재까지 사용된 쿼터 단위의 총합.
     */
    public int usedUnits() {
        return usedUnits;
    }
}
