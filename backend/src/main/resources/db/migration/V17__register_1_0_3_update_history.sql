-- 1.0.3(14): main 반영 변경 기준. 공개 시각은 스토어 출시일이 아닌 내역 공개일(한국 시간 2026-11-25).
INSERT INTO service_updates (title, app_version, published_at)
VALUES ('추천과 설정이 더 편리해졌어요 (빌드 14)', '1.0.3', '2026-11-24 15:00:00.000000');
SET @release_update_id = LAST_INSERT_ID();
INSERT INTO service_update_changes (update_id, change_order, category, description)
VALUES
  (@release_update_id, 0, 'APP', '메뉴에서 버전별 업데이트 내역을 확인할 수 있어요. 로그인하지 않아도 메뉴와 업데이트 내역을 열 수 있어요.'),
  (@release_update_id, 1, 'APP', '처음 사용하는 분을 위한 기능 안내의 강조 영역과 건너뛰기 버튼 배치를 다듬었어요.'),
  (@release_update_id, 2, 'APP', '로그인 후 회원 상태가 화면에 바로 반영되도록 개선하고 중복 추천 요청을 줄였어요.'),
  (@release_update_id, 3, 'APP', '동의 설정 화면에서 뒤로 가거나 화면을 닫아도 변경한 동의 상태가 앱에 반영되도록 수정했어요.'),
  (@release_update_id, 4, 'APP', '음식 검색을 재시도할 때도 동의 설정에 따라 검색·선택 이력이 저장되도록 수정했어요.'),
  (@release_update_id, 5, 'SERVER', '최근 추천받은 음식을 제외한 뒤 추천 목록이 부족하면 다른 음식으로 채우도록 개선했어요. 이력 활용 동의를 철회할 때 이력 저장 처리도 개선했어요.'),
  (@release_update_id, 6, 'FOOD', '음식 정보와 분류를 정비하고 샌드위치·빵, 토르티야 카테고리를 추가했어요.');
