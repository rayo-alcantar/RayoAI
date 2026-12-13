"""One-shot release of the approved Android 4.0.0 commit. All times in UTC."""
from datetime import datetime, timezone
import os
import time

from scripts import distribution, release

REPO = distribution.SOURCE_REPO
TAG = "4.0.0-stable"
START = datetime(2027, 1, 12, 15, tzinfo=timezone.utc)  # 09:00 Mexico City
END = datetime(2027, 1, 13, 2, tzinfo=timezone.utc)  # leave time to finish on Jan 12
API = f"repos/{REPO}"


def now():
    return datetime.now(timezone.utc)


def wait_for_window():
    delay = (START - now()).total_seconds()
    if delay > 0:
        if delay > 30 * 60:
            return False
        time.sleep(delay)
    return START <= now() < END


def validate_source(sha):
    if not release.SHA_PATTERN.fullmatch(sha) or release.run("git", "rev-parse", "HEAD") != sha:
        raise ValueError("Checkout does not match the approved release commit.")
    release.run("git", "merge-base", "--is-ancestor", sha, "origin/dev")
    data = release.metadata(TAG)
    if data["version_code"] != 48:
        raise ValueError("Expected Android versionCode 48.")
    distribution.play_notes(release.ROOT)
    if release.gh_json("api", f"{API}/actions/workflows/release.yml")["state"] != "active":
        raise ValueError("Android release workflow is disabled.")


def already_dispatched(sha):
    pages = release.gh_json("api", "--paginate", "--slurp",
                            f"{API}/actions/workflows/release.yml/runs?head_sha={sha}&per_page=100")
    for page in pages:
        for run in page["workflow_runs"]:
            if run["head_branch"] == TAG or run["display_title"] == f"Android {TAG} · both":
                print("Already requested. Check the original run:", run["html_url"])
                return True
    return False


def launch(sha, *, rehearsal):
    if not rehearsal and not wait_for_window():
        print("Outside the January 12, 2027 release window. No changes.")
        return
    validate_source(sha)
    refs = release.gh_json("api", f"{API}/git/matching-refs/tags/{TAG}")
    tag = next((r for r in refs if r["ref"] == f"refs/tags/{TAG}"), None)
    if tag and (tag["object"]["type"] != "commit" or tag["object"]["sha"] != sha):
        raise ValueError("Existing tag conflicts with the frozen release. Never move it.")
    if already_dispatched(sha):
        return
    if rehearsal:
        print(f"Read-only rehearsal OK: {TAG} {sha}, {START.isoformat()}, GitHub + Play production.")
        return
    if not START <= now() < END:
        return
    if not tag:
        # GITHUB_TOKEN does not trigger a second workflow on this tag push.
        release.run("gh", "api", "--method", "POST", f"{API}/git/refs",
                    "-f", f"ref=refs/tags/{TAG}", "-f", f"sha={sha}")
    ref = release.gh_json("api", f"{API}/git/ref/tags/{TAG}")["object"]
    if ref["type"] != "commit" or ref["sha"] != sha:
        raise ValueError("Tag verification failed.")
    if not START <= now() < END or already_dispatched(sha):
        return
    # Dispatch on the tag so the provenance checks see the exact build SHA.
    release.run("gh", "workflow", "run", "release.yml", "--repo", REPO, "--ref", TAG,
                "-f", f"tag={TAG}", "-f", "destinations=both", "-f", "publication_order=parallel",
                "-f", "play_track=production", "-f", "play_status=completed", "-f", "send_for_review=true")
    print("Release queued. Store approval and availability are separate.")


if __name__ == "__main__":
    if os.environ["GITHUB_REPOSITORY"] != REPO or os.environ["GITHUB_REF"] != "refs/heads/dev":
        raise SystemExit("Unexpected repository or branch.")
    launch(os.environ["RELEASE_COMMIT"], rehearsal=os.environ["GITHUB_EVENT_NAME"] != "schedule")
