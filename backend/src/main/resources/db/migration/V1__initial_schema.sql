-- Backend JPA 엔티티와 Batch 메타데이터의 MySQL 8.4 초기 스키마.
-- 기존 비어 있지 않은 운영 스키마는 baseline-on-migrate 설정으로 버전 1에 등록.
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `BATCH_JOB_EXECUTION` (
  `JOB_EXECUTION_ID` bigint NOT NULL,
  `VERSION` bigint DEFAULT NULL,
  `JOB_INSTANCE_ID` bigint NOT NULL,
  `CREATE_TIME` datetime(6) NOT NULL,
  `START_TIME` datetime(6) DEFAULT NULL,
  `END_TIME` datetime(6) DEFAULT NULL,
  `STATUS` varchar(10) DEFAULT NULL,
  `EXIT_CODE` varchar(2500) DEFAULT NULL,
  `EXIT_MESSAGE` varchar(2500) DEFAULT NULL,
  `LAST_UPDATED` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`JOB_EXECUTION_ID`),
  KEY `JOB_INST_EXEC_FK` (`JOB_INSTANCE_ID`),
  CONSTRAINT `JOB_INST_EXEC_FK` FOREIGN KEY (`JOB_INSTANCE_ID`) REFERENCES `BATCH_JOB_INSTANCE` (`JOB_INSTANCE_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `BATCH_JOB_EXECUTION_CONTEXT` (
  `JOB_EXECUTION_ID` bigint NOT NULL,
  `SHORT_CONTEXT` varchar(2500) NOT NULL,
  `SERIALIZED_CONTEXT` text,
  PRIMARY KEY (`JOB_EXECUTION_ID`),
  CONSTRAINT `JOB_EXEC_CTX_FK` FOREIGN KEY (`JOB_EXECUTION_ID`) REFERENCES `BATCH_JOB_EXECUTION` (`JOB_EXECUTION_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `BATCH_JOB_EXECUTION_PARAMS` (
  `JOB_EXECUTION_ID` bigint NOT NULL,
  `PARAMETER_NAME` varchar(100) NOT NULL,
  `PARAMETER_TYPE` varchar(100) NOT NULL,
  `PARAMETER_VALUE` varchar(2500) DEFAULT NULL,
  `IDENTIFYING` char(1) NOT NULL,
  KEY `JOB_EXEC_PARAMS_FK` (`JOB_EXECUTION_ID`),
  CONSTRAINT `JOB_EXEC_PARAMS_FK` FOREIGN KEY (`JOB_EXECUTION_ID`) REFERENCES `BATCH_JOB_EXECUTION` (`JOB_EXECUTION_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `BATCH_JOB_EXECUTION_SEQ` (
  `ID` bigint NOT NULL,
  `UNIQUE_KEY` char(1) NOT NULL,
  UNIQUE KEY `UNIQUE_KEY_UN` (`UNIQUE_KEY`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `BATCH_JOB_INSTANCE` (
  `JOB_INSTANCE_ID` bigint NOT NULL,
  `VERSION` bigint DEFAULT NULL,
  `JOB_NAME` varchar(100) NOT NULL,
  `JOB_KEY` varchar(32) NOT NULL,
  PRIMARY KEY (`JOB_INSTANCE_ID`),
  UNIQUE KEY `JOB_INST_UN` (`JOB_NAME`,`JOB_KEY`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `BATCH_JOB_SEQ` (
  `ID` bigint NOT NULL,
  `UNIQUE_KEY` char(1) NOT NULL,
  UNIQUE KEY `UNIQUE_KEY_UN` (`UNIQUE_KEY`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `BATCH_STEP_EXECUTION` (
  `STEP_EXECUTION_ID` bigint NOT NULL,
  `VERSION` bigint NOT NULL,
  `STEP_NAME` varchar(100) NOT NULL,
  `JOB_EXECUTION_ID` bigint NOT NULL,
  `CREATE_TIME` datetime(6) NOT NULL,
  `START_TIME` datetime(6) DEFAULT NULL,
  `END_TIME` datetime(6) DEFAULT NULL,
  `STATUS` varchar(10) DEFAULT NULL,
  `COMMIT_COUNT` bigint DEFAULT NULL,
  `READ_COUNT` bigint DEFAULT NULL,
  `FILTER_COUNT` bigint DEFAULT NULL,
  `WRITE_COUNT` bigint DEFAULT NULL,
  `READ_SKIP_COUNT` bigint DEFAULT NULL,
  `WRITE_SKIP_COUNT` bigint DEFAULT NULL,
  `PROCESS_SKIP_COUNT` bigint DEFAULT NULL,
  `ROLLBACK_COUNT` bigint DEFAULT NULL,
  `EXIT_CODE` varchar(2500) DEFAULT NULL,
  `EXIT_MESSAGE` varchar(2500) DEFAULT NULL,
  `LAST_UPDATED` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`STEP_EXECUTION_ID`),
  KEY `JOB_EXEC_STEP_FK` (`JOB_EXECUTION_ID`),
  CONSTRAINT `JOB_EXEC_STEP_FK` FOREIGN KEY (`JOB_EXECUTION_ID`) REFERENCES `BATCH_JOB_EXECUTION` (`JOB_EXECUTION_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `BATCH_STEP_EXECUTION_CONTEXT` (
  `STEP_EXECUTION_ID` bigint NOT NULL,
  `SHORT_CONTEXT` varchar(2500) NOT NULL,
  `SERIALIZED_CONTEXT` text,
  PRIMARY KEY (`STEP_EXECUTION_ID`),
  CONSTRAINT `STEP_EXEC_CTX_FK` FOREIGN KEY (`STEP_EXECUTION_ID`) REFERENCES `BATCH_STEP_EXECUTION` (`STEP_EXECUTION_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `BATCH_STEP_EXECUTION_SEQ` (
  `ID` bigint NOT NULL,
  `UNIQUE_KEY` char(1) NOT NULL,
  UNIQUE KEY `UNIQUE_KEY_UN` (`UNIQUE_KEY`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `consent_documents` (
  `id` binary(16) NOT NULL,
  `content_hash` varchar(64) NOT NULL,
  `content_url` varchar(500) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `effective_at` datetime(6) NOT NULL,
  `existing_member_confirmation_version` varchar(50) DEFAULT NULL,
  `required` bit(1) NOT NULL,
  `title` varchar(100) NOT NULL,
  `consent_type` enum('CRASH_DIAGNOSTICS','GOOGLE_PROFILE','HISTORY_USAGE','PERSONALIZED_ADS','PRIVACY_PROCESSING','SERVICE_TERMS') NOT NULL,
  `document_version` varchar(50) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_consent_document_type_version` (`consent_type`,`document_version`),
  KEY `idx_consent_document_type_effective` (`consent_type`,`effective_at`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `food_ai_recipe_ingredients` (
  `recipe_id` bigint NOT NULL,
  `amount` varchar(100) NOT NULL,
  `ingredient_name` varchar(100) NOT NULL,
  `ingredient_order` int NOT NULL,
  PRIMARY KEY (`recipe_id`,`ingredient_order`),
  CONSTRAINT `FKabu03xpkmrcelsp23v2jk9kik` FOREIGN KEY (`recipe_id`) REFERENCES `food_ai_recipes` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `food_ai_recipe_steps` (
  `recipe_id` bigint NOT NULL,
  `step` text NOT NULL,
  `step_order` int NOT NULL,
  PRIMARY KEY (`recipe_id`,`step_order`),
  CONSTRAINT `FKiume14ochyo6mcy2gmxf8w9b5` FOREIGN KEY (`recipe_id`) REFERENCES `food_ai_recipes` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `food_ai_recipes` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `cooking_time_minutes` int NOT NULL,
  `difficulty` varchar(30) NOT NULL,
  `serving` varchar(30) NOT NULL,
  `source_type` varchar(30) NOT NULL,
  `summary` varchar(500) NOT NULL,
  `food_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK4a7e7xd4ebt7oen9h7knvyk4l` (`food_id`),
  CONSTRAINT `FKatiy7bh37f9943b7iolfnivww` FOREIGN KEY (`food_id`) REFERENCES `foods` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `food_category_options` (
  `option_cd` varchar(20) NOT NULL,
  `option_name` varchar(20) NOT NULL,
  PRIMARY KEY (`option_cd`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `food_collection_cursors` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `cuisine_type` varchar(100) NOT NULL,
  `next_index` int NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKocp66semngpf0vketc9ssaael` (`cuisine_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `food_cuisine_type_options` (
  `option_cd` varchar(20) NOT NULL,
  `option_name` varchar(20) NOT NULL,
  PRIMARY KEY (`option_cd`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `food_recommendation_exposure_events` (
  `id` binary(16) NOT NULL,
  `exposed_at` datetime(6) NOT NULL,
  `exposure_id` binary(16) NOT NULL,
  `food_id` bigint NOT NULL,
  `member_id` binary(16) NOT NULL,
  `policy_version` varchar(30) NOT NULL,
  `position` int NOT NULL,
  `recommendation_type` enum('COMMON','PERSONALIZED') NOT NULL,
  `selected_at` datetime(6) DEFAULT NULL,
  `selection_event_id` binary(16) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_food_recommendation_exposure_position` (`exposure_id`,`position`),
  UNIQUE KEY `uk_food_recommendation_selection_member_event` (`member_id`,`selection_event_id`),
  KEY `idx_food_recommendation_exposure_member_time` (`member_id`,`exposed_at`),
  KEY `idx_food_recommendation_exposure_quality` (`policy_version`,`recommendation_type`,`exposed_at`),
  KEY `idx_food_recommendation_exposure_retention` (`exposed_at`,`id`),
  KEY `idx_food_recommendation_exposure_member_food_selected` (`member_id`,`food_id`,`selected_at`),
  KEY `idx_food_recommendation_exposure_member_selected` (`member_id`,`selected_at`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `food_recommendation_quality_aggregates` (
  `id` binary(16) NOT NULL,
  `aggregation_date` date NOT NULL,
  `average_selected_position` decimal(10,4) DEFAULT NULL,
  `calculated_at` datetime(6) NOT NULL,
  `exposure_count` bigint NOT NULL,
  `food_diversity_rate` decimal(10,8) NOT NULL,
  `policy_version` varchar(30) NOT NULL,
  `recommendation_type` enum('COMMON','PERSONALIZED') NOT NULL,
  `repeat_exposure_rate` decimal(10,8) NOT NULL,
  `selection_count` bigint NOT NULL,
  `selection_rate` decimal(10,8) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_food_recommendation_quality_date_policy_type` (`aggregation_date`,`policy_version`,`recommendation_type`),
  KEY `idx_food_recommendation_quality_retention` (`aggregation_date`,`policy_version`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `food_search_preference_aggregates` (
  `id` binary(16) NOT NULL,
  `calculated_at` datetime(6) NOT NULL,
  `member_id` binary(16) NOT NULL,
  `policy_version` varchar(30) NOT NULL,
  `preference_key` varchar(100) NOT NULL,
  `preference_type` enum('CATEGORY','CUISINE_TYPE','FOOD','TAG') NOT NULL,
  `score` decimal(19,8) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_food_search_preference_member_condition_policy` (`member_id`,`preference_type`,`preference_key`,`policy_version`),
  KEY `idx_food_search_preference_member_policy` (`member_id`,`policy_version`),
  KEY `idx_food_search_preference_policy_calculated` (`policy_version`,`calculated_at`,`member_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `food_search_preference_aggregation_runs` (
  `id` binary(16) NOT NULL,
  `calculated_at` datetime(6) NOT NULL,
  `completed_at` datetime(6) NOT NULL,
  `policy_version` varchar(30) NOT NULL,
  `status` enum('COMPLETED','FAILED','STOPPED','UNKNOWN') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_food_search_preference_aggregation_run` (`policy_version`,`calculated_at`),
  KEY `idx_food_search_preference_aggregation_run_retention` (`status`,`calculated_at`),
  KEY `idx_food_search_preference_aggregation_run_policy_status` (`policy_version`,`status`,`calculated_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `food_search_sessions` (
  `id` binary(16) NOT NULL,
  `category_codes` varchar(500) NOT NULL,
  `condition_fingerprint` varchar(64) NOT NULL,
  `cuisine_type_codes` varchar(500) NOT NULL,
  `member_id` binary(16) NOT NULL,
  `normalized_query` varchar(100) NOT NULL,
  `query` varchar(100) NOT NULL,
  `result_count` int NOT NULL,
  `searched_at` datetime(6) NOT NULL,
  `tag_codes` varchar(1000) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_food_search_session_id_member` (`id`,`member_id`),
  KEY `idx_food_search_session_retention` (`searched_at`,`id`),
  KEY `idx_food_search_session_member_searched` (`member_id`,`searched_at`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `food_selection_events` (
  `id` binary(16) NOT NULL,
  `event_id` binary(16) NOT NULL,
  `food_id` bigint NOT NULL,
  `member_id` binary(16) NOT NULL,
  `occurred_at` datetime(6) NOT NULL,
  `position` int NOT NULL,
  `search_session_id` binary(16) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_food_selection_event_member_event` (`member_id`,`event_id`),
  KEY `idx_food_selection_event_retention` (`occurred_at`,`id`),
  KEY `idx_food_selection_event_member_food_occurred` (`member_id`,`food_id`,`occurred_at`,`id`),
  KEY `idx_food_selection_event_member_occurred` (`member_id`,`occurred_at`,`id`),
  KEY `idx_food_selection_event_session_member` (`search_session_id`,`member_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `food_tag_options` (
  `option_cd` varchar(20) NOT NULL,
  `option_name` varchar(20) NOT NULL,
  PRIMARY KEY (`option_cd`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `food_tags` (
  `food_id` bigint NOT NULL,
  `tag` varchar(50) NOT NULL,
  UNIQUE KEY `uk_food_tags_food_id_tag` (`food_id`,`tag`),
  CONSTRAINT `FKrq5gohukl3j89uws2wxers7yk` FOREIGN KEY (`food_id`) REFERENCES `foods` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `foods` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `category` varchar(20) NOT NULL,
  `cuisine_type` varchar(20) NOT NULL,
  `description` text NOT NULL,
  `english_name` varchar(80) DEFAULT NULL,
  `image_url` varchar(1000) NOT NULL,
  `name` varchar(30) NOT NULL,
  `short_description` varchar(300) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKgu4lheu25oim303hu3y8up1g0` (`english_name`),
  KEY `idx_food_cuisine_type_id` (`cuisine_type`,`id`),
  KEY `idx_food_category_id` (`category`,`id`),
  KEY `idx_food_cuisine_type_category_id` (`cuisine_type`,`category`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `liked_foods` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) NOT NULL,
  `food_id` bigint NOT NULL,
  `member_id` binary(16) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_liked_food_member_food` (`member_id`,`food_id`),
  KEY `idx_liked_food_member_created` (`member_id`,`created_at`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `member_consents` (
  `id` binary(16) NOT NULL,
  `decided_at` datetime(6) NOT NULL,
  `decision` enum('AGREED','DECLINED') NOT NULL,
  `consent_document_id` binary(16) NOT NULL,
  `member_id` binary(16) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_member_consent_member_decided` (`member_id`,`decided_at`,`id`),
  KEY `idx_member_consent_document_decided` (`consent_document_id`,`decided_at`,`id`),
  CONSTRAINT `FKeudjxmhuw7rgwvs3mh9nb3ooh` FOREIGN KEY (`consent_document_id`) REFERENCES `consent_documents` (`id`),
  CONSTRAINT `FKrdj9x2clqsq59b8ithww2hdfx` FOREIGN KEY (`member_id`) REFERENCES `member_profiles` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `member_history_usage_consents` (
  `member_id` binary(16) NOT NULL,
  `agreed_at` datetime(6) NOT NULL,
  `policy_version` varchar(50) NOT NULL,
  `state` varchar(20) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  `withdrawn_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`member_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `member_profiles` (
  `id` binary(16) NOT NULL,
  `birth_year` int DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `gender` varchar(1) DEFAULT NULL,
  `sso_external_id` varchar(150) DEFAULT NULL,
  `sso_provider` varchar(30) DEFAULT NULL,
  `status` enum('ACTIVE','WITHDRAWN') NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  `withdrawn_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_member_profile_sso_account` (`sso_provider`,`sso_external_id`),
  KEY `idx_member_profile_tombstone_retention` (`status`,`withdrawn_at`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `member_recommendation_categories` (
  `member_id` binary(16) NOT NULL,
  `category_cd` varchar(20) NOT NULL,
  PRIMARY KEY (`member_id`,`category_cd`),
  CONSTRAINT `FKavj5e2v45b4eipur8bb9xuhow` FOREIGN KEY (`member_id`) REFERENCES `member_profiles` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `member_recommendation_cuisine_types` (
  `member_id` binary(16) NOT NULL,
  `cuisine_type_cd` varchar(20) NOT NULL,
  PRIMARY KEY (`member_id`,`cuisine_type_cd`),
  CONSTRAINT `FKfuqji6gbvmgtmu4dluayk5xqg` FOREIGN KEY (`member_id`) REFERENCES `member_profiles` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `member_refresh_tokens` (
  `id` binary(16) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `device_id` varchar(100) NOT NULL,
  `expires_at` datetime(6) NOT NULL,
  `last_used_at` datetime(6) DEFAULT NULL,
  `platform` varchar(30) NOT NULL,
  `revocation_reason` enum('ACCOUNT_DELETED','LOGOUT','REUSE_DETECTED','ROTATED','SECURITY_RESET') DEFAULT NULL,
  `revoked_at` datetime(6) DEFAULT NULL,
  `token_family_id` binary(16) NOT NULL,
  `token_hash` varchar(64) NOT NULL,
  `member_id` binary(16) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_member_refresh_token_hash` (`token_hash`),
  KEY `idx_member_refresh_token_member` (`member_id`),
  KEY `idx_member_refresh_token_family` (`token_family_id`),
  KEY `idx_member_refresh_token_retention` (`expires_at`,`revoked_at`,`id`),
  CONSTRAINT `FK777hu7bg5jts552i2sc5bmnh2` FOREIGN KEY (`member_id`) REFERENCES `member_profiles` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mukbang_search_results` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `cuisine_type` varchar(100) NOT NULL,
  `food_name` varchar(100) NOT NULL,
  `query` varchar(200) NOT NULL,
  `result_order` int NOT NULL,
  `video_id` varchar(30) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_mukbang_search_result` (`cuisine_type`,`food_name`,`query`,`video_id`),
  KEY `idx_mukbang_search_result_retention` (`cuisine_type`,`food_name`,`query`,`result_order`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mukbang_videos` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `creator` varchar(100) NOT NULL,
  `last_collected_at` datetime(6) NOT NULL,
  `likes` bigint DEFAULT NULL,
  `thumbnail_url` varchar(1000) NOT NULL,
  `title` varchar(300) NOT NULL,
  `uploaded_at` datetime(6) NOT NULL,
  `video_id` varchar(30) NOT NULL,
  `views` bigint NOT NULL,
  `youtube_url` varchar(1000) NOT NULL,
  `food_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_mukbang_video_food_video_id` (`food_id`,`video_id`),
  KEY `idx_mukbang_video_food_uploaded` (`food_id`,`uploaded_at`,`id`),
  KEY `idx_mukbang_video_food_likes` (`food_id`,`likes`,`id`),
  KEY `idx_mukbang_video_food_views` (`food_id`,`views`,`id`),
  CONSTRAINT `FKne4d1v9075ru7i61ig1rvvksg` FOREIGN KEY (`food_id`) REFERENCES `foods` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

-- Spring Batch의 MySQL incrementer가 사용하는 초기 시퀀스 행.
INSERT INTO BATCH_STEP_EXECUTION_SEQ (ID, UNIQUE_KEY) VALUES (0, '0');
INSERT INTO BATCH_JOB_EXECUTION_SEQ (ID, UNIQUE_KEY) VALUES (0, '0');
INSERT INTO BATCH_JOB_SEQ (ID, UNIQUE_KEY) VALUES (0, '0');

/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;


