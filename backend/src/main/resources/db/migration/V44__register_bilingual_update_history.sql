-- 내역 공개일: 한국 시간 2026-12-27. 과거 스토어 출시일을 소급해 지정하지 않음
-- 기존 한국어 원문·공개 시각은 보존하고 누락 버전과 일본어 검수본만 등록
INSERT INTO service_updates (title, app_version, published_at)
VALUES ('로그인과 동의 설정 개선', '1.0.4', '2026-12-26 15:00:00.000000');
SET @release_update_id = LAST_INSERT_ID();
INSERT INTO service_update_changes (update_id, change_order, category, description)
VALUES
  (@release_update_id, 0, 'APP', '로그인 후 회원 상태가 화면에 반영되고, 검색 재시도 시 동의 설정에 따라 이력이 저장되도록 수정했어요.'),
  (@release_update_id, 1, 'APP', '동의 설정 화면을 닫아도 변경한 동의 상태가 앱에 반영되도록 수정했어요.');
INSERT INTO service_updates (title, app_version, published_at)
VALUES ('앱 배포 버전 갱신', '1.0.5', '2026-12-26 15:00:00.000000');
SET @release_update_id = LAST_INSERT_ID();
INSERT INTO service_update_changes (update_id, change_order, category, description)
VALUES
  (@release_update_id, 0, 'APP', '앱의 배포 버전과 빌드 번호를 갱신했어요. 새로운 사용자 기능은 추가하지 않았어요.');
INSERT INTO service_updates (title, app_version, published_at)
VALUES ('검색 결과를 미리 확인해 보세요', '1.0.6', '2026-12-26 15:00:00.000000');
SET @release_update_id = LAST_INSERT_ID();
INSERT INTO service_update_changes (update_id, change_order, category, description)
VALUES
  (@release_update_id, 0, 'APP', '검색 조건에 맞는 음식 수를 미리 확인하고 필터를 더 편하게 선택할 수 있도록 개선했어요.');
INSERT INTO service_updates (title, app_version, published_at)
VALUES ('일본어 콘텐츠 제공 기반 준비', '1.0.7', '2026-12-26 15:00:00.000000');
SET @release_update_id = LAST_INSERT_ID();
INSERT INTO service_update_changes (update_id, change_order, category, description)
VALUES
  (@release_update_id, 0, 'SERVER', '일본어 음식 정보와 검색을 제공하기 위한 서버 기반을 준비했어요.');
INSERT INTO service_updates (title, app_version, published_at)
VALUES ('한국 내 서비스의 일본어 지원', '1.0.8', '2026-12-26 15:00:00.000000');
SET @release_update_id = LAST_INSERT_ID();
INSERT INTO service_update_changes (update_id, change_order, category, description)
VALUES
  (@release_update_id, 0, 'APP', '기기 언어에 따른 기본 표시와 앱 내 한국어·일본어 선택을 지원해요. 일반 화면에서는 메뉴 오른쪽 상단 아이콘으로 언어를 바꿀 수 있어요.'),
  (@release_update_id, 1, 'APP', '로그인 안내와 설정 화면의 중복 언어 선택을 정리했어요. 언어를 바꿔도 기존 동의 상태는 유지돼요.'),
  (@release_update_id, 2, 'SERVER', '일본어 약관·개인정보 동의 문서·고객지원 안내와 변경 이력을 제공해요.');

INSERT INTO service_update_translations (update_id, locale, title)
SELECT id, 'ja', '料理のおすすめと検索を始めましょう' FROM service_updates WHERE app_version = '1.0.0';
INSERT INTO service_update_translation_changes (update_id, locale, change_order, category, description)
SELECT id, 'ja', 0, 'APP', '料理の種類やカテゴリーを選んで、好みに合う料理のおすすめを受け取れます。' FROM service_updates WHERE app_version = '1.0.0'
UNION ALL
SELECT id, 'ja', 1, 'APP', '料理名やタグで検索し、詳しい情報を確認できます。' FROM service_updates WHERE app_version = '1.0.0'
UNION ALL
SELECT id, 'ja', 2, 'APP', 'お気に入りの料理をまとめて見たり、ルーレットでメニューを選んだりできます。' FROM service_updates WHERE app_version = '1.0.0'
UNION ALL
SELECT id, 'ja', 3, 'FOOD', 'さまざまな種類の料理や画像、簡単なレシピ、食事動画を探せます。' FROM service_updates WHERE app_version = '1.0.0'
UNION ALL
SELECT id, 'ja', 4, 'APP', 'GoogleまたはAppleのアカウントでログインし、おすすめの条件や個人情報の取扱いに関する同意を設定できます。' FROM service_updates WHERE app_version = '1.0.0';

INSERT INTO service_update_translations (update_id, locale, title)
SELECT id, 'ja', 'より多彩なおすすめと分かりやすいエラー案内' FROM service_updates WHERE app_version = '1.0.1';
INSERT INTO service_update_translation_changes (update_id, locale, change_order, category, description)
SELECT id, 'ja', 0, 'SERVER', '最近おすすめした料理の繰り返しを減らし、より多彩なメニューを探せるよう改善しました。' FROM service_updates WHERE app_version = '1.0.1'
UNION ALL
SELECT id, 'ja', 1, 'APP', 'リクエストに失敗したとき、原因を理解して再試行しやすいよう案内を改善しました。' FROM service_updates WHERE app_version = '1.0.1';

INSERT INTO service_update_translations (update_id, locale, title)
SELECT id, 'ja', 'おすすめの料理をスワイプで確認' FROM service_updates WHERE app_version = '1.0.2';
INSERT INTO service_update_translation_changes (update_id, locale, change_order, category, description)
SELECT id, 'ja', 0, 'APP', 'おすすめの料理カードを左右にスワイプし、隣の料理も事前に確認できます。' FROM service_updates WHERE app_version = '1.0.2'
UNION ALL
SELECT id, 'ja', 1, 'APP', '中央のおすすめカードを大きく表示し、料理を見やすくしました。' FROM service_updates WHERE app_version = '1.0.2'
UNION ALL
SELECT id, 'ja', 2, 'APP', '新しいバージョンの案内と、必要なアップデートを確認しやすくしました。' FROM service_updates WHERE app_version = '1.0.2';

INSERT INTO service_update_translations (update_id, locale, title)
SELECT id, 'ja', 'おすすめと設定がより便利に（ビルド14）' FROM service_updates WHERE app_version = '1.0.3';
INSERT INTO service_update_translation_changes (update_id, locale, change_order, category, description)
SELECT id, 'ja', 0, 'APP', 'メニューからバージョンごとの更新履歴を確認できます。ログインしていなくてもメニューと更新履歴を開けます。' FROM service_updates WHERE app_version = '1.0.3'
UNION ALL
SELECT id, 'ja', 1, 'APP', '初めて利用する方向けの機能案内で、強調する範囲とスキップボタンの配置を調整しました。' FROM service_updates WHERE app_version = '1.0.3'
UNION ALL
SELECT id, 'ja', 2, 'APP', 'ログイン後の会員状態を画面にすぐ反映し、おすすめの重複リクエストを減らしました。' FROM service_updates WHERE app_version = '1.0.3'
UNION ALL
SELECT id, 'ja', 3, 'APP', '同意設定画面から戻る、または画面を閉じる場合も、変更した同意状態をアプリに反映するよう修正しました。' FROM service_updates WHERE app_version = '1.0.3'
UNION ALL
SELECT id, 'ja', 4, 'APP', '料理検索の再試行時も、同意設定に応じて検索・選択履歴を保存するよう修正しました。' FROM service_updates WHERE app_version = '1.0.3'
UNION ALL
SELECT id, 'ja', 5, 'SERVER', '最近おすすめした料理を除外して候補が不足した場合、ほかの料理で補うよう改善しました。履歴利用への同意を撤回した際の履歴保存処理も改善しました。' FROM service_updates WHERE app_version = '1.0.3'
UNION ALL
SELECT id, 'ja', 6, 'FOOD', '料理情報と分類を見直し、サンドイッチ・パン、トルティーヤのカテゴリーを追加しました。' FROM service_updates WHERE app_version = '1.0.3';

INSERT INTO service_update_translations (update_id, locale, title)
SELECT id, 'ja', 'ログインと同意設定の改善' FROM service_updates WHERE app_version = '1.0.4';
INSERT INTO service_update_translation_changes (update_id, locale, change_order, category, description)
SELECT id, 'ja', 0, 'APP', 'ログイン後の会員状態の反映と、検索の再試行時に同意設定に応じて履歴を保存する処理を修正しました。' FROM service_updates WHERE app_version = '1.0.4'
UNION ALL
SELECT id, 'ja', 1, 'APP', '同意設定画面を閉じた後も、変更した同意状態がアプリに反映されるよう修正しました。' FROM service_updates WHERE app_version = '1.0.4';

INSERT INTO service_update_translations (update_id, locale, title)
SELECT id, 'ja', 'アプリの配布バージョン更新' FROM service_updates WHERE app_version = '1.0.5';
INSERT INTO service_update_translation_changes (update_id, locale, change_order, category, description)
SELECT id, 'ja', 0, 'APP', 'アプリの配布バージョンとビルド番号を更新しました。新しい利用者向け機能の追加はありません。' FROM service_updates WHERE app_version = '1.0.5';

INSERT INTO service_update_translations (update_id, locale, title)
SELECT id, 'ja', '検索結果の件数を事前に確認' FROM service_updates WHERE app_version = '1.0.6';
INSERT INTO service_update_translation_changes (update_id, locale, change_order, category, description)
SELECT id, 'ja', 0, 'APP', '検索条件に合う料理の件数を事前に確認できるようにし、絞り込み条件を選びやすくしました。' FROM service_updates WHERE app_version = '1.0.6';

INSERT INTO service_update_translations (update_id, locale, title)
SELECT id, 'ja', '日本語コンテンツ提供の基盤整備' FROM service_updates WHERE app_version = '1.0.7';
INSERT INTO service_update_translation_changes (update_id, locale, change_order, category, description)
SELECT id, 'ja', 0, 'SERVER', '料理情報と検索を日本語で提供するためのサーバー基盤を整備しました。' FROM service_updates WHERE app_version = '1.0.7';

INSERT INTO service_update_translations (update_id, locale, title)
SELECT id, 'ja', '韓国内サービスの日本語対応' FROM service_updates WHERE app_version = '1.0.8';
INSERT INTO service_update_translation_changes (update_id, locale, change_order, category, description)
SELECT id, 'ja', 0, 'APP', '端末の言語に応じた初期表示と、アプリ内での韓国語・日本語の選択に対応しました。通常の画面では、メニュー右上のアイコンから言語を変更できます。' FROM service_updates WHERE app_version = '1.0.8'
UNION ALL
SELECT id, 'ja', 1, 'APP', 'ログイン案内と設定画面の重複した言語選択を整理しました。言語を変更しても、同意状態は引き継がれます。' FROM service_updates WHERE app_version = '1.0.8'
UNION ALL
SELECT id, 'ja', 2, 'SERVER', '利用規約、個人情報の取扱いに関する同意文書、サポート案内、更新履歴を日本語で提供します。' FROM service_updates WHERE app_version = '1.0.8';

