#!/usr/bin/env python3
"""Write the latest GitHub release's version, size and date into the website before deploy.

Run by .github/workflows/pages.yml on every push to site/ and every published release, so the
static HTML (what search engines and no-JS visitors see) always names the current version.
Replaces these placeholders in every *.html / *.xml file under the given folder:
  {{VERSION}}  e.g. 1.2.1          {{SIZE_MB}}  e.g. 4.0
  {{RELEASE_DATE}} e.g. 2026-11-30 {{APK_SHA256}} hex digest from GitHub (or empty)
  {{BUILD}}    short commit id of this deploy (cache-buster for styles.css / app.js)
"""
import json
import os
import sys
import urllib.request
from pathlib import Path

REPO = os.environ.get("SITE_REPO", "dipesh-as-ai/Audiofy")
FALLBACK = {"VERSION": "1.2.1", "SIZE_MB": "4.0", "RELEASE_DATE": "2026-11-30", "APK_SHA256": ""}


def latest_release():
    req = urllib.request.Request(f"https://api.github.com/repos/{REPO}/releases/latest")
    req.add_header("Accept", "application/vnd.github+json")
    req.add_header("User-Agent", "audiofy-site-stamp")
    token = os.environ.get("GITHUB_TOKEN")
    if token:
        req.add_header("Authorization", f"Bearer {token}")
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.load(resp)


def values():
    try:
        rel = latest_release()
    except Exception as exc:  # never block a deploy on the API
        print(f"release lookup failed, using fallback: {exc}", file=sys.stderr)
        return FALLBACK
    apk = next((a for a in rel.get("assets", []) if a["name"].endswith(".apk")), None)
    digest = (apk or {}).get("digest") or ""
    return {
        "VERSION": rel["tag_name"].lstrip("v"),
        "SIZE_MB": f"{(apk['size'] / 1048576):.1f}" if apk else FALLBACK["SIZE_MB"],
        "RELEASE_DATE": (rel.get("published_at") or "")[:10] or FALLBACK["RELEASE_DATE"],
        "APK_SHA256": digest.removeprefix("sha256:"),
    }


def main():
    root = Path(sys.argv[1] if len(sys.argv) > 1 else "site")
    vals = dict(values())
    # Cache-buster for CSS/JS so a new deploy is never mixed with a cached old stylesheet
    vals["BUILD"] = (os.environ.get("GITHUB_SHA") or vals["VERSION"])[:8]
    for page in list(root.rglob("*.html")) + list(root.rglob("*.xml")):
        text = page.read_text(encoding="utf-8")
        new = text
        for key, val in vals.items():
            new = new.replace("{{" + key + "}}", val)
        if new != text:
            page.write_text(new, encoding="utf-8")
            print(f"stamped {page}")
    print(json.dumps(vals))


if __name__ == "__main__":
    main()
