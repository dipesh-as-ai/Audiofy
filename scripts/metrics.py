#!/usr/bin/env python3
"""Snapshot Audiofy's GitHub growth numbers into metrics/ (stdlib only).

Collects APK downloads per release, stars, and repo traffic (views, clones, referrers).
GitHub only keeps traffic for 14 days, so this is run daily (see .github/workflows/metrics.yml)
to build a permanent history.

Usage:
    METRICS_TOKEN=<token> python scripts/metrics.py            # writes metrics/
    python scripts/metrics.py --print                         # just print today's numbers

The token needs read access to the repo's Administration (traffic) and Contents.
Without a token, traffic is skipped and only public numbers are collected.
"""
import csv
import datetime as dt
import json
import os
import sys
import urllib.request
from pathlib import Path

REPO = os.environ.get("METRICS_REPO", "dipesh-as-ai/Audiofy")
TOKEN = os.environ.get("METRICS_TOKEN") or os.environ.get("GITHUB_TOKEN")
OUT = Path(__file__).resolve().parent.parent / "metrics"


def api(path):
    req = urllib.request.Request(f"https://api.github.com/repos/{REPO}{path}")
    req.add_header("Accept", "application/vnd.github+json")
    req.add_header("User-Agent", "audiofy-metrics")
    if TOKEN:
        req.add_header("Authorization", f"Bearer {TOKEN}")
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.load(resp)


def try_api(path):
    try:
        return api(path)
    except Exception as exc:  # traffic endpoints need a token with admin read
        print(f"skip {path}: {exc}", file=sys.stderr)
        return None


def collect():
    repo = api("")
    releases = api("/releases?per_page=100")
    downloads = {
        r["tag_name"]: sum(a["download_count"] for a in r["assets"] if a["name"].endswith(".apk"))
        for r in releases
    }
    views = try_api("/traffic/views")
    clones = try_api("/traffic/clones")
    referrers = try_api("/traffic/popular/referrers") or []
    return {
        "date": dt.date.today().isoformat(),
        "stars": repo["stargazers_count"],
        "watchers": repo["subscribers_count"],
        "forks": repo["forks_count"],
        "open_issues": repo["open_issues_count"],
        "downloads_total": sum(downloads.values()),
        "downloads_by_release": downloads,
        "views_14d": (views or {}).get("count"),
        "unique_visitors_14d": (views or {}).get("uniques"),
        "clones_14d": (clones or {}).get("count"),
        "daily_views": (views or {}).get("views", []),
        "referrers": referrers,
    }


def upsert_csv(path, key_fields, rows, fieldnames):
    existing = []
    if path.exists():
        with path.open(newline="", encoding="utf-8") as f:
            existing = list(csv.DictReader(f))
    index = {tuple(r[k] for k in key_fields): r for r in existing}
    for row in rows:
        index[tuple(str(row[k]) for k in key_fields)] = {k: row.get(k, "") for k in fieldnames}
    merged = sorted(index.values(), key=lambda r: tuple(r[k] for k in key_fields))
    with path.open("w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=fieldnames)
        w.writeheader()
        w.writerows(merged)
    return merged


def change(rows, field, days):
    if not rows:
        return "n/a"
    latest = rows[-1]
    cutoff = (dt.date.fromisoformat(latest["date"]) - dt.timedelta(days=days)).isoformat()
    past = [r for r in rows if r["date"] <= cutoff]
    if not past or not latest.get(field) or not past[-1].get(field):
        return "n/a"
    diff = int(latest[field]) - int(past[-1][field])
    return f"{diff:+d}"


def write(snapshot):
    OUT.mkdir(exist_ok=True)
    daily = upsert_csv(
        OUT / "daily.csv", ["date"], [snapshot],
        ["date", "downloads_total", "stars", "watchers", "forks", "open_issues",
         "views_14d", "unique_visitors_14d", "clones_14d"],
    )
    # GitHub's per-day views, so history survives past the 14-day window
    upsert_csv(
        OUT / "views.csv", ["date"],
        [{"date": v["timestamp"][:10], "views": v["count"], "uniques": v["uniques"]} for v in snapshot["daily_views"]],
        ["date", "views", "uniques"],
    )
    upsert_csv(
        OUT / "referrers.csv", ["date", "referrer"],
        [{"date": snapshot["date"], "referrer": r["referrer"], "views": r["count"], "uniques": r["uniques"]}
         for r in snapshot["referrers"]],
        ["date", "referrer", "views", "uniques"],
    )
    upsert_csv(
        OUT / "downloads.csv", ["date", "release"],
        [{"date": snapshot["date"], "release": tag, "downloads": n} for tag, n in snapshot["downloads_by_release"].items()],
        ["date", "release", "downloads"],
    )

    ref_lines = "\n".join(
        f"| {r['referrer']} | {r['count']} | {r['uniques']} |" for r in snapshot["referrers"][:10]
    ) or "| (no data yet) | | |"
    rel_lines = "\n".join(f"| {tag} | {n} |" for tag, n in snapshot["downloads_by_release"].items())
    views = snapshot["views_14d"] if snapshot["views_14d"] is not None else "needs token"
    uniques = snapshot["unique_visitors_14d"] if snapshot["unique_visitors_14d"] is not None else "needs token"
    (OUT / "README.md").write_text(
        f"""# Audiofy growth metrics

Updated {snapshot['date']} by `scripts/metrics.py` (runs daily via GitHub Actions).

| Metric | Now | 7 days | 30 days |
|---|---|---|---|
| APK downloads (all releases) | {snapshot['downloads_total']} | {change(daily, 'downloads_total', 7)} | {change(daily, 'downloads_total', 30)} |
| Stars | {snapshot['stars']} | {change(daily, 'stars', 7)} | {change(daily, 'stars', 30)} |
| Repo views (last 14 days) | {views} | | |
| Unique visitors (last 14 days) | {uniques} | | |

## Downloads by release

| Release | APK downloads |
|---|---|
{rel_lines}

## Where visitors came from (last 14 days)

| Referrer | Views | Unique |
|---|---|---|
{ref_lines}

Website visits and Download-button clicks by channel live in Google Analytics (see docs/marketing/launch-kit.md).
""",
        encoding="utf-8",
    )


def main():
    snapshot = collect()
    if "--print" in sys.argv:
        printable = {k: v for k, v in snapshot.items() if k != "daily_views"}
        print(json.dumps(printable, indent=2))
        return
    write(snapshot)
    print(f"metrics written for {snapshot['date']}: {snapshot['downloads_total']} downloads, {snapshot['stars']} stars")


if __name__ == "__main__":
    main()
