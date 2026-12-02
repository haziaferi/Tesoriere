# Tesoriere

A personal savings and budgeting app for Android and Windows, offline first. It carries the money logic of the earlier Sci-Fin app into a new codebase and records the shopping receipts that [Chatelaine](https://github.com/haziaferi/Chatelaine) exports, splitting each payment across its categories and pairing it with its bank-statement row so nothing is counted twice.

`SPEC.md` is the authority on what the app does; `SPEC-history.md` records each change to it.

## Build and test

A Kotlin Multiplatform build with JDK 21: `shared/` holds the engine, `androidApp/` and `desktopApp/` the two hosts, which have no screens until the design pass (SPEC R16). The engine's tests run on the JVM:

    ./gradlew :shared:desktopTest

CI (`.github/workflows/tests.yml`) runs them on every push and pull request, with the build of both apps, the check that the Android app declares no network permission (SPEC R08) and the self-test of the mockup scorers.

The screen mockups are written by `python design/mockups/make_mockups.py` (English and Italian, phone and PC, over `design/mockups/mockup.css`) and checked against SPEC R16's gates before a screen is built: `python tools/render_screens.py SRC_DIR OUT_DIR` draws each page in light and dark (it needs Edge or Chrome and `~/.claude/tools/headless_browser.py`), then `python tools/check_screens.py OUT_DIR` reports contrast, target size, size consistency, look-alikes and the not-stock score. `design/axis-recommendations-2026-12-01.md` lists the axes. CodeQL (`.github/workflows/codeql.yml`) analyses the Kotlin, the workflow files and the Python on every pull request to `main`, on every push to `main`, and weekly. It fails when any Kotlin file is missing from the analysis.

## How changes land

How changes land: through a pull request whose required checks pass, merged on the owner's go-ahead. The `main` ruleset requires `scan` (the publish check), `jvm` (the tests and both app builds) and `Analyze (java-kotlin)` (CodeQL). It also blocks a merge while CodeQL reports a security alert of high or critical severity, or any alert of error level. Nothing is pushed straight to `main`, and there are no version tags. The merge method is picked per pull request and named in its description:

- squash, by default, for feature and fix pull requests;
- rebase-merge when each commit was deliberately kept clean and self-contained;
- a merge commit only to sync branches, never for feature work.

The first commits reached `main` by one direct push, because an empty repository has no branch for a pull request to target.

## Personal data

The repository is public. Real statements, receipts, backups and databases never enter it (`.gitignore`); test fixtures are synthetic. `tools/publish_check.py` runs on every push and pull request (`.github/workflows/publish-check.yml`) and as the local pre-push hook.

## Licence

GPL-3.0: see `LICENSE`.
