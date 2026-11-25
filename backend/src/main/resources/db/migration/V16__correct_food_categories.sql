-- Existing food IDs and all linked data are preserved. Missing foods are skipped.
CREATE TEMPORARY TABLE food_category_correction_guard (ok INT NOT NULL CHECK (ok = 1));
START TRANSACTION;

-- Refuse unexpected source categories before changing any persistent data.
INSERT INTO food_category_correction_guard
SELECT IF(COUNT(*) = 0, 1, 0) FROM foods
WHERE english_name IN ('mala-xiangguo', 'pad-thai', 'banh-mi', 'hamburger', 'nachos', 'vietnamese-spring-rolls', 'jeyuk-bokkeum', 'fajita')
  AND NOT (
      (english_name IN ('mala-xiangguo', 'pad-thai') AND category = 'SOUP')
      OR (english_name = 'banh-mi' AND category = 'NOODLES')
      OR (english_name IN ('hamburger', 'nachos', 'jeyuk-bokkeum', 'fajita') AND category = 'MEAT')
      OR (english_name = 'vietnamese-spring-rolls' AND category = 'SALAD')
  );

-- V15 registers the newer target options SSAM and STIR_FRY.
INSERT INTO food_category_correction_guard
SELECT IF(COUNT(*) = 2, 1, 0) FROM food_category_options
WHERE option_cd IN ('STIR_FRY', 'SSAM');

INSERT INTO food_category_options (option_cd, option_name)
VALUES ('BREAD', '샌드위치·빵'), ('TORTILLA', '토르티야 요리');

UPDATE foods
SET category = CASE english_name
    WHEN 'mala-xiangguo' THEN 'STIR_FRY'
    WHEN 'pad-thai' THEN 'NOODLES'
    WHEN 'banh-mi' THEN 'BREAD'
    WHEN 'hamburger' THEN 'BREAD'
    WHEN 'nachos' THEN 'SNACK'
    WHEN 'vietnamese-spring-rolls' THEN 'SSAM'
    WHEN 'jeyuk-bokkeum' THEN 'STIR_FRY'
    WHEN 'fajita' THEN 'TORTILLA'
END
WHERE english_name IN ('mala-xiangguo', 'pad-thai', 'banh-mi', 'hamburger', 'nachos', 'vietnamese-spring-rolls', 'jeyuk-bokkeum', 'fajita');

COMMIT;
DROP TEMPORARY TABLE food_category_correction_guard;
