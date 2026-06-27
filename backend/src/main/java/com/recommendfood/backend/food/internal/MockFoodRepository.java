package com.recommendfood.backend.food.internal;

import com.recommendfood.backend.food.FoodSummary;
import com.recommendfood.backend.food.MukbangVideoSummary;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
class MockFoodRepository {

    private final List<FoodSummary> foods = List.of(
            food(1, "김치찌개", "얼큰한 한식", "잘 익은 김치와 돼지고기가 깊게 우러난 든든한 한 끼"),
            food(2, "마라탕", "중독적인 매운맛", "취향대로 고른 재료를 얼얼한 국물에 끓여 먹는 메뉴"),
            food(3, "연어덮밥", "깔끔한 일식", "부드러운 연어와 간장 소스가 밥 위에서 잘 어울리는 한 그릇"),
            food(4, "제육볶음", "매콤한 한식", "고추장 양념에 돼지고기를 볶아낸 든든한 밥반찬"),
            food(5, "돈카츠", "바삭한 일식", "두툼한 돼지고기를 바삭하게 튀긴 인기 메뉴"),
            food(6, "쌀국수", "따뜻한 동남아식", "진한 육수와 향채가 어울리는 가벼운 면 요리"),
            food(7, "토마토 파스타", "산뜻한 양식", "토마토 소스의 산미가 살아 있는 기본 파스타"),
            food(8, "비빔밥", "균형 잡힌 한식", "여러 나물과 고추장을 비벼 먹는 한 그릇 메뉴"),
            food(9, "떡볶이", "분식 대표 메뉴", "쫄깃한 떡과 매콤달콤한 양념이 어울리는 간식"),
            food(10, "초밥", "신선한 일식", "초밥 밥과 생선이 깔끔하게 어울리는 메뉴")
    );

    List<FoodSummary> findAll() {
        return foods;
    }

    private static FoodSummary food(long id, String name, String category, String shortDescription) {
        return new FoodSummary(
                id,
                name,
                category,
                shortDescription,
                shortDescription + "입니다. 앱 화면 검증과 백엔드 연동 전까지 사용하는 목 설명입니다.",
                "https://picsum.photos/seed/food-" + id + "/900/700",
                List.of(category, "추천", "목데이터"),
                List.of(new MukbangVideoSummary(
                        name + " 먹방",
                        "먹방채널",
                        "3일 전",
                        "1.2만",
                        "24만",
                        "https://img.youtube.com/vi/eIo2BaE6LxI/hqdefault.jpg",
                        "https://www.youtube.com/watch?v=eIo2BaE6LxI"
                )),
                List.of(
                        "재료를 먹기 좋은 크기로 준비합니다.",
                        "팬이나 냄비에 재료를 넣고 조리합니다.",
                        "간을 맞춘 뒤 그릇에 담아 마무리합니다."
                )
        );
    }
}
