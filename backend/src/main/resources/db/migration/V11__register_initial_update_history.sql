-- 기존 main의 버전별 변경을 정리한 초기 내역. published_at은 스토어 출시일이 아닌 내역 공개일(한국 시간 2026-11-12).
-- 기존 레코드를 덮어쓰지 않고 오래된 버전부터 추가해 같은 공개 시각에서도 최신 버전이 먼저 표시되도록 구성.
INSERT INTO service_updates (title, app_version, published_at)
VALUES ('음식 추천과 탐색을 시작해 보세요', '1.0.0', '2026-11-11 15:00:00.000000');
SET @initial_update_id = LAST_INSERT_ID();
INSERT INTO service_update_changes (update_id, change_order, category, description)
VALUES
  (@initial_update_id, 0, 'APP', '요리 유형과 카테고리를 선택해 취향에 맞는 음식을 추천받을 수 있어요.'),
  (@initial_update_id, 1, 'APP', '음식 이름과 태그로 검색하고 상세 정보를 확인할 수 있어요.'),
  (@initial_update_id, 2, 'APP', '좋아요 한 음식을 모아 보고 룰렛으로 메뉴를 고를 수 있어요.'),
  (@initial_update_id, 3, 'FOOD', '다양한 요리 유형의 음식과 이미지, 간단 레시피, 먹방 영상을 만나볼 수 있어요.'),
  (@initial_update_id, 4, 'APP', 'Google 또는 Apple 계정으로 로그인하고 추천 조건과 개인정보 동의를 설정할 수 있어요.');

INSERT INTO service_updates (title, app_version, published_at)
VALUES ('더 다양한 추천과 알기 쉬운 오류 안내', '1.0.1', '2026-11-11 15:00:00.000000');
SET @initial_update_id = LAST_INSERT_ID();
INSERT INTO service_update_changes (update_id, change_order, category, description)
VALUES
  (@initial_update_id, 0, 'SERVER', '최근 추천받은 음식의 반복을 줄여 더 다양한 메뉴를 살펴볼 수 있도록 개선했어요.'),
  (@initial_update_id, 1, 'APP', '요청에 실패했을 때 문제를 이해하고 다시 시도하기 쉽도록 안내 문구를 개선했어요.');

INSERT INTO service_updates (title, app_version, published_at)
VALUES ('추천 음식을 더 편하게 넘겨 보세요', '1.0.2', '2026-11-11 15:00:00.000000');
SET @initial_update_id = LAST_INSERT_ID();
INSERT INTO service_update_changes (update_id, change_order, category, description)
VALUES
  (@initial_update_id, 0, 'APP', '추천 음식 카드를 좌우로 밀어 넘기고 양옆의 음식을 미리 볼 수 있어요.'),
  (@initial_update_id, 1, 'APP', '가운데 추천 카드를 더 크게 표시해 음식에 집중할 수 있도록 개선했어요.'),
  (@initial_update_id, 2, 'APP', '새 버전 안내와 필요한 업데이트를 확인할 수 있도록 개선했어요.');
