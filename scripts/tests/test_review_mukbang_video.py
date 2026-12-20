import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location("review_mukbang_video", Path(__file__).parents[1] / "review_mukbang_video.py")
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


class ReviewSqlTest(unittest.TestCase):
    def test_approval_requires_current_row_version_and_checked_unrestricted_video(self):
        sql = module.review_sql(7, 2, "APPROVED", "영상·썸네일 검수 완료")
        self.assertIn("WHERE id = 7 AND version = 2", sql)
        self.assertIn("version = version + 1", sql)
        self.assertIn("youtube_age_restriction = 'NOT_RESTRICTED'", sql)
        self.assertIn("safety_checked_at IS NOT NULL", sql)
        self.assertIn("SELECT ROW_COUNT() AS affected_rows", sql)

    def test_blocking_unknown_video_is_allowed_and_note_cannot_inject_sql(self):
        note = "'; DELETE FROM foods; --"
        sql = module.review_sql(7, 0, "BLOCKED", note)
        self.assertNotIn(note, sql)
        self.assertIn(note.encode().hex(), sql)
        self.assertNotIn("AND youtube_age_restriction", sql)
        self.assertIn("review_status = 'BLOCKED'", sql)

    def test_pending_and_boundary_length(self):
        self.assertIn("'PENDING'", module.review_sql(1, 0, "PENDING", "a" * 500))

    def test_rejects_invalid_inputs(self):
        for args in [(0, 0, "PENDING", "note"), (1, -1, "BLOCKED", "note"),
                     (1, 0, "SAFE", "note"), (1, 0, "APPROVED", " "),
                     (1, 0, "BLOCKED", "a" * 501)]:
            with self.subTest(args=args), self.assertRaises(ValueError):
                module.review_sql(*args)
