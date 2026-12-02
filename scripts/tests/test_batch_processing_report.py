"""업무 처리량의 누락·부분 실패·재실행·보고 경계 회귀 검증."""
import copy
import unittest

from scripts.tests.test_daily_operations_report import report, sample, NOW, UTC


class ProcessingSummaryTest(unittest.TestCase):
    def test_native_json_key_order_does_not_change_display_order(self):
        data = sample()
        row = data['processingResults'][0]
        row['metrics'] = dict(reversed(list(row['metrics'].items())))
        _, body = report.summarize(data, NOW, UTC)
        self.assertIn('선택 음식 30건 / 수집 음식 30건 / 영상 연결 upsert 3,273건', body)

    def test_measured_zero_is_distinct_from_unmeasured_and_unavailable(self):
        data = sample()
        data['processingResults'][0]['metrics'] = dict.fromkeys(data['processingResults'][0]['metrics'], 0)
        subject, body = report.summarize(data, NOW, UTC)
        self.assertIn('[정상]', subject)
        self.assertIn('영상 연결 upsert 0건', body)
        self.assertNotIn('read 10', body)
        for results, expected in (([], '미집계'), (None, '확인 불가')):
            data['processingResults'] = results
            subject, body = report.summarize(data, NOW, UTC)
            self.assertIn('[확인 필요]', subject)
            self.assertIn(expected, body)
            self.assertNotIn('영상 연결 upsert 0건', body)

    def test_repeated_completed_executions_are_summed_but_upper_boundary_and_running_are_excluded(self):
        data = sample()
        for identifier, status, end in ((2, 'COMPLETED', data['jobs'][0]['endedAt']),
                                         (3, 'COMPLETED', data['end']), (4, 'STARTED', None)):
            data['jobs'].append(dict(data['jobs'][0], id=identifier, status=status, endedAt=end))
            data['processingResults'].append(dict(copy.deepcopy(data['processingResults'][0]),
                                                   executionId=identifier, stepId=identifier))
        _, body = report.summarize(data, NOW, UTC)
        self.assertIn('영상 연결 upsert 6,546건', body)
        self.assertNotIn('영상 연결 upsert 13,092건', body)

    def test_failed_partial_commits_are_separate_from_success(self):
        data = sample()
        data['jobs'].append(dict(data['jobs'][0], id=2, status='FAILED'))
        data['processingResults'].append(dict(copy.deepcopy(data['processingResults'][0]), executionId=2,
                                               stepId=2, stepStatus='FAILED', recordingStatus='RECORDING',
                                               metrics={'selectedFoods': 0, 'processedFoods': 0, 'upsertedVideos': 7}))
        _, body = report.summarize(data, NOW, UTC)
        self.assertIn('구간 내 완료 실행 처리량: 선택 음식 30건 / 수집 음식 30건 / 영상 연결 upsert 3,273건', body)
        self.assertIn('실패·중단 실행의 커밋된 부분 처리량: 선택 음식 0건 / 수집 음식 0건 / 영상 연결 upsert 7건', body)
        self.assertIn('기록 불완전', body)

    def test_invalid_metrics_and_duplicate_steps_cannot_look_healthy(self):
        for changes in ({'stepId': None}, {'stepName': 'unknown'},
                        {'recordingStatus': 'RECORDING'}, {'metrics': []}, {'metrics': None},
                        {'metrics': {'selectedFoods': -1, 'processedFoods': 0, 'upsertedVideos': 0}},
                        {'metrics': {'selectedFoods': True, 'processedFoods': 0, 'upsertedVideos': 0}}):
            with self.subTest(changes=changes):
                data = sample()
                data['processingResults'][0].update(changes)
                subject, body = report.summarize(data, NOW, UTC)
                self.assertIn('[확인 필요]', subject)
                self.assertIn('기록 불완전', body)
        data = sample()
        data['processingResults'] *= 2
        _, body = report.summarize(data, NOW, UTC)
        self.assertIn('영상 연결 upsert 3,273건', body)
        self.assertIn('기록 불완전', body)

    def test_unknown_additional_keys_are_ignored_even_when_their_values_are_not_counts(self):
        data = sample()
        data['processingResults'][0]['metrics']['futureMetric'] = {'unrecognized': True}
        subject, body = report.summarize(data, NOW, UTC)
        self.assertIn('[정상]', subject)
        self.assertIn('영상 연결 upsert 3,273건', body)
        self.assertNotIn('futureMetric', body)

    def test_missing_metric_is_unmeasured_and_other_metrics_remain_visible(self):
        for metrics in ({}, {'selectedFoods': 30, 'processedFoods': 30}):
            with self.subTest(metrics=metrics):
                data = sample()
                data['processingResults'][0]['metrics'] = metrics
                subject, body = report.summarize(data, NOW, UTC)
                self.assertIn('[확인 필요]', subject)
                self.assertIn('미집계 지표:', body)
                self.assertIn('영상 연결 upsert', body)
                self.assertNotIn('영상 연결 upsert 0건', body)
                if metrics:
                    self.assertIn('선택 음식 30건 / 수집 음식 30건', body)

    def test_partial_metric_history_does_not_turn_missing_values_into_zero(self):
        data = sample()
        data['jobs'].append(dict(data['jobs'][0], id=2))
        data['processingResults'].append(dict(data['processingResults'][0], executionId=2, stepId=2,
                                               metrics={'selectedFoods': 10, 'processedFoods': 10}))
        subject, body = report.summarize(data, NOW, UTC)
        self.assertIn('[확인 필요]', subject)
        self.assertIn('선택 음식 40건 / 수집 음식 40건 / 영상 연결 upsert 3,273건', body)
        self.assertIn('미집계 지표: 영상 연결 upsert', body)

    def test_invalid_known_counts_are_not_added_and_valid_counts_are_preserved(self):
        for value in (None, True, -1, '3', 1.5):
            with self.subTest(value=value):
                data = sample()
                data['processingResults'][0]['metrics'].update(selectedFoods=value, upsertedVideos=value)
                subject, body = report.summarize(data, NOW, UTC)
                self.assertIn('[확인 필요]', subject)
                self.assertIn('수집 음식 30건', body)
                self.assertIn('기록 불완전 1개 Step', body)
                self.assertNotIn('영상 연결 upsert 0건', body)

    def test_old_missing_result_and_policy_skip_are_explicit(self):
        data = sample()
        data['processingResults'][0].update(metrics=None, recordingStatus=None)
        _, body = report.summarize(data, NOW, UTC)
        self.assertIn('미집계', body)
        name = 'foodSearchHistoryRetentionStep'
        data['processingResults'][0].update(stepName=name, recordingStatus='SKIPPED',
                                             skipReason='AGGREGATION_NOT_COMPLETED',
                                             metrics=dict.fromkeys(report.PROCESSING_METRICS[name], 0))
        # 실행 이름도 실제 검색 이력 정리 Job과 일치
        data['jobs'][0]['name'] = 'foodSearchHistoryRetentionJob'
        subject, body = report.summarize(data, NOW, UTC)
        self.assertIn('작업 생략 1회: 선행 집계 완료 기록 없음', body)
        self.assertIn('[확인 필요]', subject)

    def test_multi_step_job_counts_cleanup_and_aggregation_without_overwriting(self):
        first = {'executionId': 1, 'stepId': 1, 'stepName': 'foodSearchPreferenceConsentCleanupStep',
                 'stepStatus': 'COMPLETED', 'recordingStatus': 'COMPLETE', 'metrics': {'cleanedMembers': 2}}
        second = dict(first, stepId=2, stepName='foodSearchPreferenceAggregationStep',
                      metrics={'processedMembers': 3, 'savedAggregates': 9, 'consentExcludedMembers': 1})
        lines, issue = report.processing_summary([{'id': 1}], [first, second])
        self.assertFalse(issue)
        self.assertIn('미동의 정리 회원 2건 / 처리 회원 3건 / 집계 저장 9건 / 동의 제외 회원 1건', '\n'.join(lines))
