# Contributing

1. Branch from `main`; run `python tools/ci_checks.py mojibake|reserved|links` locally (all must pass).
2. Do not bump `version.json` unless shipping a real APK update (in-app update reads its apkUrl).
3. Repo/CI-only changes: tag a patch (e.g. v5.2.1); CI builds the release + source zip automatically.
4. App feature changes: bump versionCode/versionName, attach APK to the release, update apkUrl.
5. Open a PR using the template; CI must be green.
