-- Preserve existing option labels, unrelated tags and food IDs. Skip absent foods.

START TRANSACTION;

INSERT INTO food_category_options (option_cd, option_name) VALUES
    ('PANCAKE', '전·부침개'),
    ('SNACK', '간식·분식'),
    ('CURRY', '카레·커리'),
    ('PORRIDGE', '죽'),
    ('HOT_POT', '전골')
ON DUPLICATE KEY UPDATE option_cd = option_cd;

INSERT INTO food_tag_options (option_cd, option_name, group_code) VALUES
    ('CHICKEN', '닭고기', 'INGREDIENT'),
    ('EGG', '달걀', 'INGREDIENT'),
    ('MUSHROOM', '버섯', 'INGREDIENT'),
    ('COCONUT', '코코넛', 'INGREDIENT'),
    ('RICE_CAKE', '떡', 'INGREDIENT'),
    ('FISH', '생선', 'INGREDIENT'),
    ('SHRIMP', '새우', 'INGREDIENT'),
    ('SQUID', '오징어', 'INGREDIENT'),
    ('POTATO', '감자', 'INGREDIENT'),
    ('KIMCHI', '김치', 'INGREDIENT'),
    ('WHEAT_FLOUR', '밀가루', 'INGREDIENT'),
    ('BREAD', '빵', 'FOOD_FORM'),
    ('SOUP', '국물', 'FOOD_FORM'),
    ('STEW', '스튜', 'FOOD_FORM'),
    ('RICE_BOWL', '덮밥', 'FOOD_FORM'),
    ('PORRIDGE', '죽', 'FOOD_FORM'),
    ('CURRY', '커리', 'FOOD_FORM'),
    ('DUMPLING', '만두', 'FOOD_FORM'),
    ('TORTILLA', '토르티야', 'FOOD_FORM'),
    ('BRAISED', '조림', 'COOKING_METHOD'),
    ('BOILED', '삶은', 'COOKING_METHOD'),
    ('UMAMI', '감칠맛', 'FLAVOR'),
    ('SWEET_SPICY', '매콤달콤한', 'FLAVOR'),
    ('WOK_HEI', '불맛', 'FLAVOR'),
    ('SALTY', '짭짤한', 'FLAVOR'),
    ('CHEWY', '쫄깃한', 'TEXTURE_TEMPERATURE'),
    ('CRUNCHY', '아삭한', 'TEXTURE_TEMPERATURE'),
    ('MOIST', '촉촉한', 'TEXTURE_TEMPERATURE'),
    ('SOLO', '혼밥', 'DINING_CONTEXT'),
    ('LATE_NIGHT', '야식', 'DINING_CONTEXT'),
    ('BAR_FOOD', '술안주', 'DINING_CONTEXT'),
    ('BREAKFAST', '아침식사', 'DINING_CONTEXT'),
    ('RESTORATIVE', '보양식', 'DINING_CONTEXT'),
    ('QUICK', '빠른조리', 'MEAL_CHARACTERISTICS')
ON DUPLICATE KEY UPDATE option_cd = option_cd;

UPDATE foods SET category = 'TORTILLA' WHERE category = 'MEAT' AND english_name IN ('taco', 'burrito', 'quesadilla', 'enchilada', 'chimichanga');

UPDATE foods SET category = 'PORRIDGE' WHERE category = 'SOUP' AND english_name IN ('dongji-red-bean-porridge', 'jeonbokjuk');

UPDATE foods SET category = 'HOT_POT' WHERE category = 'SOUP' AND english_name IN ('hot-pot', 'sukiyaki', 'dakhanmari');

UPDATE foods SET category = 'CURRY' WHERE category = 'SOUP' AND english_name IN ('green-curry', 'red-curry');

DELETE ft FROM food_tags ft JOIN foods f ON f.id = ft.food_id WHERE f.english_name = 'chinese-fried-rice' AND ft.tag = 'FRIED';

DELETE ft FROM food_tags ft JOIN foods f ON f.id = ft.food_id WHERE f.english_name = 'khao-pad' AND ft.tag = 'BEEF';

DELETE ft FROM food_tags ft JOIN foods f ON f.id = ft.food_id WHERE f.english_name = 'khao-pad' AND ft.tag = 'SPICY';

INSERT INTO food_tags (food_id, tag)
SELECT id, 'BAR_FOOD' FROM foods WHERE english_name IN ('fried-chicken', 'kimchi-jeon', 'lamb-skewers', 'nachos', 'samgyeopsal', 'sashimi', 'nakji-bokkeum')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'BEEF' FROM foods WHERE english_name IN ('malatang', 'mala-xiangguo', 'hot-pot', 'tteokguk', 'burrito', 'nachos', 'chimichanga', 'lasagna')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'BOILED' FROM foods WHERE english_name IN ('suyuk', 'hainanese-chicken-rice', 'dakhanmari')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'BRAISED' FROM foods WHERE english_name IN ('nikujaga', 'galbi-jjim')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'BREAKFAST' FROM foods WHERE english_name IN ('jeonbokjuk', 'ochazuke', 'onigiri', 'miso-shiru')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'CHEWY' FROM foods WHERE english_name IN ('tteokbokki', 'tteokguk', 'sujebi', 'nakji-bokkeum', 'ramen', 'tsukemen', 'dakhanmari')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'CHICKEN' FROM foods WHERE english_name IN ('chawanmushi', 'omurice', 'chicken-nanban', 'oyakodon', 'dakgalbi', 'samgyetang', 'dakhanmari', 'quesadilla', 'enchilada', 'tamale', 'sopa-de-lima', 'hainanese-chicken-rice')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'CRUNCHY' FROM foods WHERE english_name IN ('som-tam', 'vietnamese-spring-rolls', 'yangjangpi', 'gado-gado')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'CURRY' FROM foods WHERE english_name IN ('green-curry', 'red-curry')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'DUMPLING' FROM foods WHERE english_name IN ('xiaolongbao', 'wonton-noodle-soup')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'EGG' FROM foods WHERE english_name IN ('wonton-noodle-soup', 'sushi', 'ramen', 'katsudon', 'tsukemen', 'oden', 'chawanmushi', 'omurice', 'chicken-nanban', 'goya-champuru', 'oyakodon', 'bibimbap', 'gimbap', 'oyster-rice-soup', 'tteokguk', 'bibim-guksu', 'pad-thai', 'khao-pad', 'nasi-goreng', 'gado-gado', 'quiche-lorraine')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'FISH' FROM foods WHERE english_name IN ('grilled-mackerel', 'sashimi')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'GRILLED' FROM foods WHERE english_name IN ('bun-cha')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'HOT_SOUP' FROM foods WHERE english_name IN ('dakhanmari', 'mushroom-soup')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'KIMCHI' FROM foods WHERE english_name IN ('kimchi-jeon', 'kimchi-jjigae', 'budae-jjigae')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'LATE_NIGHT' FROM foods WHERE english_name IN ('fried-chicken', 'tteokbokki', 'sundae', 'pizza', 'ramen')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'MOIST' FROM foods WHERE english_name IN ('suyuk', 'hainanese-chicken-rice', 'oyakodon')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'MUSHROOM' FROM foods WHERE english_name IN ('mala-xiangguo', 'hot-pot', 'sukiyaki', 'chawanmushi', 'japchae', 'tom-yum-kung', 'cream-pasta', 'pizza', 'risotto', 'boeuf-bourguignon')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'PORK' FROM foods WHERE english_name IN ('mapo-tofu', 'okonomiyaki', 'yakisoba', 'red-curry')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'PORRIDGE' FROM foods WHERE english_name IN ('dongji-red-bean-porridge', 'jeonbokjuk')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'POTATO' FROM foods WHERE english_name IN ('nikujaga', 'kalguksu', 'gamjatang', 'dakhanmari', 'sujebi', 'gado-gado', 'minestrone', 'clam-chowder')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'RESTORATIVE' FROM foods WHERE english_name IN ('jeonbokjuk', 'samgyetang', 'dakhanmari')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'RICE_BOWL' FROM foods WHERE english_name IN ('gyudon', 'katsudon', 'tendon', 'oyakodon', 'mapo-tofu', 'pad-kra-pao-moo-sab')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'RICE_CAKE' FROM foods WHERE english_name IN ('tteokguk', 'dakhanmari')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'SALTY' FROM foods WHERE english_name IN ('miso-shiru', 'onigiri', 'nachos')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'SEAFOOD' FROM foods WHERE english_name IN ('khao-pad', 'nasi-goreng')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'SHRIMP' FROM foods WHERE english_name IN ('jjamppong', 'yangjangpi', 'chili-shrimp', 'wonton-noodle-soup', 'sushi', 'tendon', 'chawanmushi', 'ceviche', 'vietnamese-spring-rolls', 'pad-thai', 'khao-pad', 'tom-yum-kung', 'nasi-goreng', 'paella')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'SOLO' FROM foods WHERE english_name IN ('gimbap', 'onigiri', 'gyudon', 'katsudon', 'oyakodon', 'ramen', 'udon', 'tendon', 'banh-mi')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'SQUID' FROM foods WHERE english_name IN ('jjamppong', 'yangjangpi', 'paella')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'STIR_FRIED' FROM foods WHERE english_name IN ('khao-pad', 'chinese-fried-rice', 'omurice')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'SWEET_SPICY' FROM foods WHERE english_name IN ('tteokbokki', 'dakgalbi', 'chili-shrimp', 'jeyuk-bokkeum')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'TOFU' FROM foods WHERE english_name IN ('hot-pot', 'kimchi-jjigae', 'budae-jjigae')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'TORTILLA' FROM foods WHERE english_name IN ('taco', 'burrito', 'quesadilla', 'enchilada', 'chimichanga', 'fajita')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'UMAMI' FROM foods WHERE english_name IN ('wonton-noodle-soup', 'tsukemen', 'gyukatsu', 'oden', 'sukiyaki', 'chawanmushi', 'agedashi-tofu', 'takoyaki', 'miso-shiru', 'kimchi-jjigae', 'budae-jjigae', 'oyster-rice-soup', 'tteokguk', 'sundubu-jjigae', 'nakji-bokkeum', 'pozole', 'tom-yum-kung', 'som-tam', 'paella', 'clam-chowder')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'WHEAT_FLOUR' FROM foods WHERE english_name IN ('sujebi', 'kalguksu', 'okonomiyaki', 'takoyaki', 'kimchi-jeon')
ON DUPLICATE KEY UPDATE tag = tag;

INSERT INTO food_tags (food_id, tag)
SELECT id, 'WOK_HEI' FROM foods WHERE english_name IN ('jjamppong', 'chinese-fried-rice')
ON DUPLICATE KEY UPDATE tag = tag;

COMMIT;
