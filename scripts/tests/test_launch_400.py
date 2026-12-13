from datetime import timedelta
import unittest
from unittest.mock import patch

from scripts import launch_400 as launch

SHA = "a" * 40
TAG_REF = {"ref": "refs/tags/4.0.0-stable", "object": {"type": "commit", "sha": SHA}}
EMPTY = [{"workflow_runs": []}]


class Launch400Test(unittest.TestCase):
    def setUp(self):
        self.now = self.mock(launch, "now", return_value=launch.START)
        self.sleep = self.mock(launch.time, "sleep")
        self.run = self.mock(launch.release, "run", return_value=SHA)
        self.api = self.mock(launch.release, "gh_json")
        self.metadata = self.mock(launch.release, "metadata", return_value={"version_code": 48})
        self.mock(launch.distribution, "play_notes")

    def mock(self, obj, name, **kwargs):
        patcher = patch.object(obj, name, **kwargs)
        self.addCleanup(patcher.stop)
        return patcher.start()

    def writes(self):
        return [c.args for c in self.run.call_args_list if c.args[0] == "gh"]

    def test_time_guard(self):
        self.assertEqual(launch.START.isoformat(), "2027-01-12T15:00:00+00:00")
        for moment in (launch.START - timedelta(hours=1), launch.END,
                       launch.START.replace(year=2026), launch.START.replace(year=2028)):
            self.now.return_value = moment
            launch.launch(SHA, rehearsal=False)
        self.sleep.assert_not_called()
        self.api.assert_not_called()
        self.run.assert_not_called()

    def test_early_trigger_waits_and_rechecks_clock(self):
        self.now.return_value = launch.START - timedelta(minutes=23)
        self.assertFalse(launch.wait_for_window())
        self.sleep.assert_called_once_with(1380)
        self.now.side_effect = [launch.START - timedelta(minutes=8), launch.START]
        self.assertTrue(launch.wait_for_window())

    def test_manual_rehearsal_never_writes_even_on_launch_day(self):
        self.api.side_effect = [{"state": "active"}, [], EMPTY]
        launch.launch(SHA, rehearsal=True)
        self.assertFalse(self.writes())

    def test_dispatch_on_verified_tag_with_both_destinations(self):
        self.api.side_effect = [{"state": "active"}, [], EMPTY, TAG_REF, EMPTY]
        launch.launch(SHA, rehearsal=False)
        create, dispatch = self.writes()
        self.assertIn("ref=refs/tags/4.0.0-stable", create)
        self.assertIn(f"sha={SHA}", create)
        self.assertEqual(dispatch[dispatch.index("--ref")+1], launch.TAG)
        for arg in ("release.yml", "tag=4.0.0-stable", "destinations=both",
                    "publication_order=parallel", "play_track=production",
                    "play_status=completed", "send_for_review=true"):
            self.assertIn(arg, dispatch)

    def test_resume_only_after_tag_without_dispatch(self):
        self.api.side_effect = [{"state": "active"}, [TAG_REF], EMPTY, TAG_REF, EMPTY]
        launch.launch(SHA, rehearsal=False)
        self.assertEqual(len(self.writes()), 1)
        self.assertIn("workflow", self.writes()[0])

    def test_existing_run_or_conflicting_tag_prevents_dispatch(self):
        prior = [{"workflow_runs": [{"head_branch": launch.TAG, "html_url": "test"}]}]
        self.api.side_effect = [{"state": "active"}, [TAG_REF], prior]
        launch.launch(SHA, rehearsal=False)
        self.api.side_effect = [{"state": "active"}, [dict(TAG_REF, object={"type":"commit", "sha":"b"*40})]]
        with self.assertRaises(ValueError):
            launch.launch(SHA, rehearsal=False)
        self.assertFalse(self.writes())

    def test_mismatched_checkout_or_version_rejected(self):
        with self.assertRaises(ValueError):
            launch.launch("b"*40, rehearsal=False)
        self.metadata.return_value = {"version_code": 49}
        with self.assertRaises(ValueError):
            launch.launch(SHA, rehearsal=False)
        self.assertFalse(self.writes())

    def test_tag_changed_after_creation(self):
        self.api.side_effect = [{"state": "active"}, [], EMPTY,
                                {"object": {"type": "commit", "sha": "b"*40}}]
        with self.assertRaises(ValueError):
            launch.launch(SHA, rehearsal=False)
        self.assertEqual(len(self.writes()), 1)
        self.assertNotIn("workflow", self.writes()[0])
