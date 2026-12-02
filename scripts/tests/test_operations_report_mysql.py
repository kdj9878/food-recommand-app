"""보고서의 실제 MySQL 8.4 조회·트랜잭션·UTC 경계 검증."""
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import unittest

from scripts.tests.test_daily_operations_report import report, NOW, sample

ROOT = Path(__file__).resolve().parents[2]


@unittest.skipUnless(os.environ.get('RUN_OPERATIONS_REPORT_MYSQL_TESTS') == '1', 'MySQL Testcontainers 명시 실행 필요')
class OperationsReportMySqlTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        import pymysql
        from testcontainers.community.mysql import MySqlContainer
        container = MySqlContainer('mysql:8.4', dialect='pymysql', dbname='operations_report_test')
        container.start()
        cls.addClassCleanup(container.stop)
        cls.db = pymysql.connect(host=container.get_container_host_ip(), port=int(container.get_exposed_port(3306)),
                                 user=container.username, password=container.password, database=container.dbname,
                                 charset='utf8mb4', autocommit=True, client_flag=pymysql.constants.CLIENT.MULTI_STATEMENTS)
        cls.addClassCleanup(cls.db.close)
        migration = ROOT / 'backend/src/main/resources/db/migration'
        cls.execute((migration / 'V1__initial_schema.sql').read_text())
        cls.execute((migration / 'V5__create_apple_token_revocation_jobs.sql').read_text())
        cls.execute((migration / 'V18__create_batch_step_processing_results.sql').read_text())

    @classmethod
    def execute(cls, sql):
        result = []
        with cls.db.cursor() as cursor:
            cursor.execute(sql)
            while True:
                if cursor.description:
                    result.extend(json.loads(row[0]) for row in cursor.fetchall())
                if not cursor.nextset():
                    break
        return result

    def setUp(self):
        self.db.rollback()
        self.execute('DELETE FROM BATCH_STEP_EXECUTION; DELETE FROM BATCH_JOB_EXECUTION_PARAMS; '
                     'DELETE FROM BATCH_JOB_EXECUTION; DELETE FROM BATCH_JOB_INSTANCE; '
                     'DELETE FROM mukbang_videos; DELETE FROM foods; DELETE FROM apple_token_revocation_jobs;')

    def execution(self, identifier, status, created, ended=None, job=None):
        job = job or report.JOBS[0][0]
        with self.db.cursor() as cursor:
            cursor.execute('INSERT INTO BATCH_JOB_INSTANCE (JOB_INSTANCE_ID,VERSION,JOB_NAME,JOB_KEY) VALUES (%s,0,%s,%s)',
                           (identifier, job, str(identifier)))
            cursor.execute('INSERT INTO BATCH_JOB_EXECUTION (JOB_EXECUTION_ID,VERSION,JOB_INSTANCE_ID,CREATE_TIME,START_TIME,END_TIME,STATUS) VALUES (%s,0,%s,%s,%s,%s,%s)',
                           (identifier, identifier, created, created, ended, status))
            step_name = job.removesuffix('Job') + 'Step'
            cursor.execute('INSERT INTO BATCH_STEP_EXECUTION (STEP_EXECUTION_ID,VERSION,STEP_NAME,JOB_EXECUTION_ID,CREATE_TIME,STATUS,READ_COUNT,WRITE_COUNT,READ_SKIP_COUNT,WRITE_SKIP_COUNT,PROCESS_SKIP_COUNT,ROLLBACK_COUNT) VALUES (%s,0,%s,%s,%s,%s,10,8,1,2,3,4)',
                           (identifier, step_name, identifier, created, status))
            if step_name in report.PROCESSING_METRICS:
                metrics = {key: 0 for key in report.PROCESSING_METRICS[step_name]}
                if job == report.JOBS[0][0]:
                    metrics.update(selectedFoods=30, processedFoods=30, upsertedVideos=3273)
                cursor.execute('INSERT INTO batch_step_processing_results VALUES (%s,%s,%s,NULL,%s,%s)',
                               (identifier, 'COMPLETE' if status == 'COMPLETED' else 'RECORDING', json.dumps(metrics), created, created))

    def test_latest_old_success_failures_and_long_running_jobs_survive_window_filter(self):
        self.execution(1, 'COMPLETED', '2026-11-20 03:00:00', '2026-11-20 03:10:00')
        self.execution(2, 'FAILED', '2026-11-27 03:00:00', '2026-11-27 03:10:00')
        self.execution(3, 'STARTED', '2026-11-25 03:00:00')
        self.execution(4, 'COMPLETED', '2026-11-27 03:00:00', '2026-11-27 03:10:00', 'unrelatedSyntheticJob')
        rows = self.execute(report.metadata_sql(report.period(NOW)[0], timezone.utc))
        self.assertEqual({row['id'] for row in rows}, {1, 2, 3})
        self.assertEqual(next(row for row in rows if row['id'] == 2)['skip'], 6)
        data = sample(); data['jobs'] = rows
        _, body = report.summarize(data, NOW, timezone.utc)
        self.assertIn('먹방 영상 수집: 실행 중', body)
        self.assertIn('11-20 12:10 KST', body)
        self.assertIn('실패·중단: 1회', body)

    def test_completed_steps_are_aggregated_once_and_read_only_transaction_is_closed(self):
        self.execution(1, 'COMPLETED', '2026-11-26 23:00:00', '2026-11-27 03:10:00')
        rows = self.execute(report.metadata_sql(report.period(NOW)[0], timezone.utc))
        self.assertEqual(len(rows), 1)
        self.assertEqual((rows[0]['read'], rows[0]['write'], rows[0]['rollback']), (10, 8, 4))
        from pymysql.constants import SERVER_STATUS
        self.assertFalse(self.db.server_status & SERVER_STATUS.SERVER_STATUS_IN_TRANS)
        data = sample(); data['jobs'] = rows
        data['processingResults'] = self.execute(report.processing_sql(report.period(NOW)[0], timezone.utc))
        self.assertIn('영상 연결 upsert 3,273건', report.summarize(data, NOW, timezone.utc)[1])

    def test_five_am_korean_schedule_matches_korean_metadata_at_nine_am(self):
        name = 'foodSearchPreferenceAggregationJob'
        self.execution(1, 'COMPLETED', '2026-11-28 05:00:00', '2026-11-28 05:01:00', name)
        rows = self.execute(report.metadata_sql(report.period(NOW)[0], report.KST))
        data = sample()
        data['jobs'] = rows
        data['processingResults'] = self.execute(report.processing_sql(report.period(NOW)[0], report.KST))
        data['settings'] = {key:dict(value, enabled=key==name) for key,value in data['settings'].items()}

        subject, body = report.summarize(data, NOW, report.KST, metadata_zone=report.KST)

        self.assertIn('[정상]', subject)
        self.assertIn('검색 선호도 집계: 정상 완료', body)
        self.assertIn('최근 성공: 11-28 05:01 KST', body)
        self.assertIn('처리 회원 0건', body)

    def test_missing_processing_result_is_preserved_and_does_not_hide_job_status(self):
        self.execution(1, 'COMPLETED', '2026-11-27 03:00:00', '2026-11-27 03:10:00')
        self.execute('DELETE FROM batch_step_processing_results;')
        rows = self.execute(report.processing_sql(report.period(NOW)[0], timezone.utc))
        self.assertEqual(len(rows), 1)
        self.assertIsNone(rows[0]['metrics'])
        data = sample()
        data['jobs'] = self.execute(report.metadata_sql(report.period(NOW)[0], timezone.utc))
        data['processingResults'] = rows
        subject, body = report.summarize(data, NOW, timezone.utc)
        self.assertIn('먹방 영상 수집: 정상 완료', body)
        self.assertIn('미집계', body)
        self.assertIn('[확인 필요]', subject)
        self.assertNotIn('영상 연결 upsert 0건', body)

    def test_processing_results_have_one_row_per_step_and_snapshot_is_closed(self):
        name = 'foodSearchPreferenceAggregationJob'
        self.execution(1, 'COMPLETED', '2026-11-27 03:00:00', '2026-11-27 03:10:00', name)
        with self.db.cursor() as cursor:
            cursor.execute("INSERT INTO BATCH_STEP_EXECUTION (STEP_EXECUTION_ID,VERSION,STEP_NAME,JOB_EXECUTION_ID,CREATE_TIME,STATUS) VALUES (2,0,'foodSearchPreferenceConsentCleanupStep',1,'2026-11-27 03:00:00','COMPLETED')")
            cursor.execute("INSERT INTO batch_step_processing_results VALUES (2,'COMPLETE',%s,NULL,'2026-11-27 03:00:00','2026-11-27 03:00:00')", (json.dumps({'cleanedMembers': 2}),))
        results = self.execute(report.processing_sql(report.period(NOW)[0], timezone.utc))
        self.assertEqual({row['stepId'] for row in results}, {1, 2})
        self.assertTrue(all('version' not in row for row in results))
        with self.db.cursor() as cursor:
            cursor.execute('SHOW COLUMNS FROM batch_step_processing_results')
            self.assertNotIn('schema_version', {row[0] for row in cursor.fetchall()})
        self.assertEqual(next(row['metrics'] for row in results if row['stepId'] == 2), {'cleanedMembers': 2})
        from pymysql.constants import SERVER_STATUS
        self.assertFalse(self.db.server_status & SERVER_STATUS.SERVER_STATUS_IN_TRANS)
        lines, issue = report.processing_summary([{'id': 1}], results)
        self.assertFalse(issue)
        self.assertIn('미동의 정리 회원 2건', '\n'.join(lines))

    def test_video_window_is_half_open_and_pending_does_not_expose_identifiers(self):
        self.execute("INSERT INTO foods (id,name,english_name,category,cuisine_type,description,short_description,image_url) VALUES (1,'synthetic','synthetic-food','RICE','KR','synthetic','synthetic','/synthetic.png');")
        with self.db.cursor() as cursor:
            for identifier, collected in enumerate(('2026-11-26 23:59:59', '2026-11-27 00:00:00', '2026-11-27 23:59:59', '2026-11-28 00:00:00'), 1):
                cursor.execute('INSERT INTO mukbang_videos (id,creator,last_collected_at,likes,thumbnail_url,title,uploaded_at,video_id,views,youtube_url,food_id) VALUES (%s,%s,%s,0,%s,%s,%s,%s,0,%s,1)',
                               (identifier, 'synthetic', collected, 'synthetic', 'synthetic', '2026-01-01', f'synthetic-{identifier}', 'synthetic'))
            for index, status in enumerate(('PENDING', 'EXHAUSTED', 'COMPLETED'), 1):
                cursor.execute('INSERT INTO apple_token_revocation_jobs (id,member_id,encrypted_refresh_token,encryption_iv,key_version,status,attempt_count,created_at,updated_at) VALUES (%s,%s,%s,%s,%s,%s,0,%s,%s)',
                               (bytes([index])*16, bytes([index])*16, b'synthetic', b'x'*12, 'synthetic', status, '2026-01-01', '2026-01-01'))
        rows = self.execute(report.counts_sql(*report.period(NOW)))
        self.assertEqual(rows, [{'kind':'counts','videos':2,'foods':1,'applePending':1,'appleExhausted':1}])
        self.assertNotIn('synthetic', json.dumps(rows))

    def test_failure_details_include_each_step_and_job_without_steps_read_only(self):
        self.execution(10, 'FAILED', '2026-11-27 03:00:00', '2026-11-27 03:10:00')
        self.execution(11, 'STOPPED', '2026-11-27 04:00:00', '2026-11-27 04:10:00')
        self.execution(12, 'COMPLETED', '2026-11-27 05:00:00', '2026-11-27 05:10:00')
        self.execute("DELETE FROM BATCH_STEP_EXECUTION WHERE JOB_EXECUTION_ID=11; "
                     "UPDATE BATCH_JOB_EXECUTION SET EXIT_CODE='FAILED', EXIT_MESSAGE='java.lang.IllegalStateException: synthetic' WHERE JOB_EXECUTION_ID=10; "
                     "UPDATE BATCH_STEP_EXECUTION SET STATUS='FAILED', EXIT_MESSAGE='java.sql.SQLException: synthetic' WHERE JOB_EXECUTION_ID=10; "
                     "INSERT INTO BATCH_STEP_EXECUTION (STEP_EXECUTION_ID,VERSION,STEP_NAME,JOB_EXECUTION_ID,CREATE_TIME,STATUS,READ_COUNT,WRITE_COUNT,ROLLBACK_COUNT) "
                     "VALUES (20,0,'cleanupStep',10,'2026-11-27 03:00:00','COMPLETED',0,0,0);")
        rows = self.execute(report.failure_sql([10, 11]))
        self.assertEqual(len(rows), 3)
        failed = next(row for row in rows if row['stepId'] == 10)
        self.assertEqual(failed['exitCode'], 'FAILED')
        self.assertEqual(failed['stepStatus'], 'FAILED')
        self.assertIn('SQLException', failed['stepExitMessage'])
        self.assertEqual(failed['rollback'], 4)
        self.assertIsNone(next(row for row in rows if row['id'] == 11)['stepId'])
        self.assertNotIn(12, {row['id'] for row in rows})
        from pymysql.constants import SERVER_STATUS
        self.assertFalse(self.db.server_status & SERVER_STATUS.SERVER_STATUS_IN_TRANS)


if __name__ == '__main__':
    unittest.main()
