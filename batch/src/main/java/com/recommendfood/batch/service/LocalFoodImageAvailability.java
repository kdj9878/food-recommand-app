package com.recommendfood.batch.service;

import static com.recommendfood.common.utils.TextUtils.imageSlug;

import java.nio.file.Files;
import java.nio.file.Path;

/** 로컬 개발에서 승인된 PNG 파일의 존재 여부를 확인하는 저장소. */
public class LocalFoodImageAvailability implements FoodImageAvailability {

    private final Path directory;

    /**
     * @param directory 필수 로컬 음식 이미지 디렉터리
     * @throws IllegalArgumentException 디렉터리 설정이 없거나 비어 있는 경우
     */
    public LocalFoodImageAvailability(String directory) {
        if (directory == null || directory.isBlank()) {
            throw new IllegalArgumentException("Food image directory is required for local storage.");
        }
        this.directory = Path.of(directory);
    }

    @Override
    public boolean exists(String englishName) {
        return Files.isRegularFile(directory.resolve(imageSlug(englishName) + ".png"));
    }
}
