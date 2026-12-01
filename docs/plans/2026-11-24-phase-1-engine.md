# Tesoriere phase 1: scaffold and engine, implementation plan

**Goal:** phase 1 of `SPEC.md` R44: a Kotlin Multiplatform build at the repository root with no screens, Sci-Fin's engine ported piece by piece (R17, R18), and Tesoriere's own logic on top (payments R20–R25, statement import R26, Chatelaine receipts R27–R35, pairing R36–R40, edge cases R41–R42). Every level of R43 except the device walk runs green in CI.
**Approach:** the engine stays Sci-Fin's shape: pure functions `(ProfileData, inputs) -> ProfileData`, testable with no database. Each piece is read from Sci-Fin at commit `2892110`, its rules are written into `SPEC.md` first, then its tests (ported from Sci-Fin's where they exist, plus the spec's acceptance figures), then the code. Expenses move from Sci-Fin's one-key transaction to a `Payment` with a source and parts; every other money movement stays a Sci-Fin ledger `Transaction`. Storage (Room) comes after the engine, so the schema is written once against the finished model.
**Stack:** Kotlin 2.4.10, Kotlin Multiplatform (Android + desktop JVM), AGP 9.3.2, Gradle 9.7.1, Room KMP 2.8.4 with KSP, kotlinx-serialization 1.11.0, kotlinx-datetime 0.7.1, JUnit 4 through `kotlin("test")`, JDK 21. The same pins as Sci-Fin's `native/gradle/libs.versions.toml`, which build offline on this machine.
**Spec:** `SPEC.md` (47 live rules; R16 open). Sci-Fin's source: the sibling folder `../Sci-Fin`, spec `scifinspec.md`, code under `native/shared/src/…/app/scifin/{engine,model,data}`, read at `2892110` (`git show 2892110:<path>`). Chatelaine's receipt rules: `../Tidy up & organize project/SPEC.md`, rules 98, 113, 122–126 and 139, at `9e2859c`.
**Carry out with:** `dev-engineering-suite:plan-runner`; tick each step as it is done.
**Status:** done, 2026-11-29. Tasks 1-25 landed in PRs 1-8. The plan's PR numbers run one behind from its PR 5 on, because an extra PR 5 merged a purchase recorded twice: the plan's PR 5 is PR 6, and Task 25 became PR 7 and PR 8. The steps were ticked when phase 1 closed; the `## Progress` log says when and how each was done.

## Applies to every task

- **Package and layout.** Every Kotlin package starts with `com.hazia.tesoriere` (R03). Ported code keeps Sci-Fin's package names under the new root (`com.hazia.tesoriere.model`, `.engine`, `.data`) so a port can be diffed against its source; new logic goes in feature packages (`.payments`, `.statements`, `.receipts`, `.pairing`). Engine code goes in `shared/src/commonMain`; JVM-only code (crypto, clock, files) in `shared/src/jvmCommon`; tests in `shared/src/desktopTest`.
- **Spec before code.** A task that ports or builds a piece starts by writing that piece's rules into `SPEC.md` with `dev-engineering-suite:project-spec-writer` in Change mode (new rules take the next free numbers, R49 onward; `SPEC-history.md` gets one line each), then runs speccheck:
  `python "<plugin>/skills/project-spec-writer/scripts/speccheck.py" SPEC.md` → `speccheck: 0 BLOCK, 0 ASK, 0 REPORT`.
  The rules say what Tesoriere does, in Tesoriere's words; Sci-Fin's spec is never copied (R17 Not).
- **Tests cite the spec.** Every test function carries a comment `// SPEC:Rnn` naming each rule it proves, and its name states the case in the spec's own figures. Tests use `kotlin.test` assertions, backtick names, and the `TestClock` and `Fixture` helpers from Task 3.
- **Porting.** Read each Sci-Fin file at `2892110` (`git -C <Sci-Fin> show 2892110:native/shared/src/commonMain/kotlin/app/scifin/engine/Goals.kt`), never from Sci-Fin's working tree (it holds uncommitted UI edits). Nothing from Sci-Fin's `ui/`, `i18n/` catalogues or `app/` screens state is copied (R04). Each commit that ports a file names its Sci-Fin source path and `2892110` in the message (R04).
- **No wording, no screens.** The engine returns codes (enums, sealed classes), never sentences: every visible string is the design pass's (R13, R16). Text the engine writes into the data uses the stored labels in `model/StoredLabels.kt` (Task 3; see answer 4). `shared` has no Compose dependency in phase 1; the app modules hold no composable, no Activity, no window, no label and no icon.
- **Money and time** (R20). Money is `Money = Long` in cents. No `Double` holds money anywhere in `shared/`: Sci-Fin's `moneyOf(Double)` and its `Double`-based statement amount parser are not ported. Rates and hours may stay `Double`; any product with money is rounded to `Long` at once, as Sci-Fin does.
- **No network** (R08). No dependency that needs the network; no `android.permission.INTERNET`; Task 1's check guards it.
- **Fixtures are synthetic.** Every statement, receipt file and backup under `shared/src/desktopTest/resources/` is made up: invented stores, payees and amounts, no real account numbers. `tools/publish_check.py` runs as the pre-commit hook.
- **How work lands.** One branch per pull request, cut from the previous PR's branch while it waits, rebased onto `main` after each squash merge. Never push to `main`. Commit as `haziaferi <324483733+haziaferi@users.noreply.github.com>` (local config). Each PR's description names its merge method (squash, per the README) and is merged only on the owner's go-ahead. Pull requests:
  - **PR 1** `phase1/scaffold`: Tasks 1–2.
  - **PR 2** `phase1/money-core`: Tasks 3–6.
  - **PR 3** `phase1/cycle-and-import`: Tasks 7–13.
  - **PR 4** `phase1/receipts-and-pairs`: Tasks 14, 15, 17, 18 (Task 16 joins it or follows as PR 4b, see answer 1).
  - **PR 5** `phase1/storage-and-backup`: Tasks 19–24. Task 25 runs after PR 5.
- **Commands.** From the repository root in Git Bash: `./gradlew …` (in PowerShell: `.\gradlew.bat …`). One test class: `./gradlew :shared:desktopTest --tests "com.hazia.tesoriere.payments.PaymentsTest"`. Whole suite: `./gradlew :shared:desktopTest`. Success line: `BUILD SUCCESSFUL`. A failing compile of a new test shows `Unresolved reference` and `Task :shared:compileTestKotlinDesktop FAILED`.

## Provisional choices made in this plan

Each is the cautious option; the owner can overturn any of them.

- **Sci-Fin's `data/` layer is ported** (Room database, migrations, snapshot, damaged-file guard), though the task names only `engine/` and `model/`: R18's "Damaged-file guard and migration snapshots" and R43's migration level need it. Sci-Fin's `app/AppStore` is not ported; only its persistence part becomes `ProfileRepository` (Task 21).
- **Not ported in phase 1:** Sci-Fin's entry sentence (`engine/Entry.kt`: it is wording), money and date formatting (`engine/MoneyText.kt`: display), the Italian catalogues, the Science topics (R18 row: their content is copy, decided in the design pass), notification delivery, the daily background receipt check (R29: platform scheduling), and Android's folder picker. Their engine halves are ported: reminder dates (Task 7), receipt counting (Task 15), the copy schedule (Task 24).
- **Feature switches** (R18): per-Profile flags in `Settings` for Income (`incomeEnabled`, as Sci-Fin), Accounts (`accountsEnabled`), Savings vs Owed (`savingsVsOwedEnabled`, as Sci-Fin), Science (`scienceEnabled`) and Overtime (`overtimeEnabled`); app-wide `AppState.profilesEnabled`. App lock is on while an `AppLock` row exists; automatic copy while `CopySchedule.every != "off"`, as in Sci-Fin.
- **Schema version 1 is edited in place** until the first install on the owner's device (phase 2). From then on every schema change bumps the version and adds a migration, as Sci-Fin's §12 does.
- **Payment parts and receipt lines are JSON columns** of the `payments` table (Room converters), not tables of their own: the engine reads a Profile whole, so no query needs them apart.
- **Category spent is no longer stored** (R25): `Category.spent` and `Category.lastResetMonth` are dropped, and New Month no longer resets categories.
- **A payee rule is learned only from a bank row filed under one category** (R26): a split row teaches nothing, since no one category stands for that payee.
- **Restoring a deleted category from the Trash restores its category links** (R42 decides what deleting does; the Trash restores what a delete removed, as Sci-Fin's Trash does).

## Already failing before this plan

No tests exist yet: the repository holds the spec, licence, README and `tools/publish_check.py`. `speccheck` passes on `SPEC.md` today (0 BLOCK, 0 ASK, 0 REPORT; 1 open question, R16).

## Cases to watch

- A payment dated the last day of a month counts in that month only (R20, R25): test in Task 5.
- A Sci-Fin row backdated into an earlier month moved the current month's stored spent in Sci-Fin; in Tesoriere it counts in its own month. Imported spent figures can therefore differ from Sci-Fin's for the month of import: Task 20 tests that the review's counts match and that each month's spent is the sum of that month's rows.
- Statement amounts `1.234,56`, `1,234.56`, `(12,40)`, `12,40-`, `0,5` and a bare `12` parse to whole cents with no floating point: test in Task 13.
- The same bank row arriving as OFX (with FITID) and as CSV (without) is caught by the date-amount-description key (R26): test in Task 13.
- A bank row dated exactly 3 days after the receipt is suggested; 4 days after, or 1 day before, is not; a difference of exactly 0.50 is suggested with a difference part; 0.51 is not (R37): tests in Task 17.
- A bank amount below the receipt total gives a negative difference part (see answer 5): test in Task 17.
- A receipt whose lines do not add up to its total paid is unreadable (Chatelaine's spec, rule 123, says the total is the sum of the lines): test in Task 16.
- A receipt id seen twice in one folder scan is offered once (R30 row 1): test in Task 15.
- A Chatelaine category renamed to the name of a different Tesoriere category stays linked by id (R32 row 5): test in Task 14.
- Deleting a receipt payment and restoring it keeps its pair's `bankKeys`, so the bank row is not offered again (R41): test in Task 18.
- A Sci-Fin backup with no `schemaVersion` reads as version 1; one with `app` other than `sci-fin` is refused (Sci-Fin §4.7's rules): tests in Task 20.
- A GitHub runner may lack Android platform 37; AGP installs it when licences are accepted, which hosted runners have: Task 2's first run shows it.

## Owner answers (2026-11-24)

Each answer becomes a rule in `SPEC.md` (Change mode) in the task named.

1. **The receipt file's encoding (blocks Task 16): open.** Chatelaine's spec, rule 123, lists the fields but not the encoding. It is settled in Chatelaine, by a pull request on rule 123, never in Tesoriere (R27). The builder recommends JSON (see the reply of 2026-11-24); the owner decides there. Until it merges, Tasks 14, 15 and 17 work on an in-memory `ReceiptFile` that mirrors rule 123's fields, and Task 16 waits. PR 4 lands without Task 16 if the encoding is not settled by then, and R43's receipt-fixture level stays red until it is.
2. **Every recurring expense has a category** (owner): chosen from the existing categories or created on the spot when the expense is created or edited; it cannot be saved without one. Each sweep row carries the category it was filed under at sweep time, and counts in that category's spent for its month (Task 7 amends R21 and R25: a sweep, its reconciliation and its reversal are ledger rows filed under a category, not payments, because a reversal is negative and an apportioned share is a monthly set-aside, which R21's positive-total payment cannot hold). Changing an expense's category applies to later sweeps only, as R34 does for links.
   - *Provisional, follows from 2:* a Sci-Fin recurring expense has no category, so the Sci-Fin import review (R19) asks for one per recurring expense, picked or created, and its Confirm stays off until each has one (incomplete data, R12 Not). Sci-Fin's past sweep rows arrive with no category, as answer 3's rows do.
3. **Sci-Fin rows with no category** (as proposed): on import each goal spend and card charge becomes a payment with its source and one part with no category, counted in no category's spent; the user can split it later (R24). A part's category is nullable only for these.
4. **Labels the engine writes into the data** (as proposed): the same English labels as Sci-Fin's, stored as fixed tokens; how they read on screen is the design pass's.
5. **A bank amount below the receipt's total** (as proposed): a negative difference part, filed by the user like any difference part (receipt 42.30, bank row 42.10: a −0.20 part).
6. **A payment from a Goal larger than it holds** (as proposed): it cannot be saved; a receipt review's Confirm stays off until another source is picked.
7. **The `tests` check** (as proposed): the owner adds it to the `main` ruleset's required checks after PR 1 merges.

---

### Task 1: Scaffold the Gradle build

**Files:** create `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties`, `gradlew`, `gradlew.bat`, `shared/build.gradle.kts`, `shared/src/commonMain/kotlin/com/hazia/tesoriere/AppId.kt`, `androidApp/build.gradle.kts`, `androidApp/src/main/AndroidManifest.xml`, `desktopApp/build.gradle.kts`; test in `shared/src/desktopTest/kotlin/com/hazia/tesoriere/AppIdTest.kt`
**Depends on:** none
**Provides:** modules `:shared`, `:androidApp`, `:desktopApp`; `const val APP_ID = "com.hazia.tesoriere"`; Gradle task `:androidApp:verifyNoNetworkPermission<Variant>`, wired into `check`

- [x] Copy Sci-Fin's Gradle wrapper (Gradle 9.7.1) and its version catalog's pins; drop the Compose UI libraries, `activity-compose`, `lifecycle-*` and `work-runtime` (no screen, no worker yet). `rootProject.name = "tesoriere"`; `include(":shared", ":androidApp", ":desktopApp")`.
- [x] `shared/build.gradle.kts`: plugins `kotlin.multiplatform`, `android.kotlin.multiplatform.library`, `kotlin.serialization` (KSP and Room come in Task 21); `jvmToolchain(21)`; `android { namespace = "com.hazia.tesoriere.shared"; compileSdk = 37; minSdk = 30 }`; `jvm("desktop")`; `applyDefaultHierarchyTemplate()` then a `jvmCommon` source set that `androidMain` and `desktopMain` depend on, as Sci-Fin's; `commonMain` depends on kotlinx-datetime, kotlinx-serialization-json and kotlinx-coroutines-core; `desktopTest` on `kotlin("test")` and `junit`; tests pinned to `user.language=en`, `user.country=US`.
- [x] `androidApp/build.gradle.kts`: plugin `android.application`; `namespace = "com.hazia.tesoriere"`, `applicationId = "com.hazia.tesoriere"`, `minSdk = 30`, `compileSdk = 37`, `targetSdk = 36` (Sci-Fin's), `versionCode = 1`, `versionName = "0.1.0"`; depends on `:shared`. Register, per variant through `androidComponents.onVariants`, a task `verifyNoNetworkPermission<Variant>` that reads `SingleArtifact.MERGED_MANIFEST` and fails with `android.permission.INTERNET is declared; SPEC R08 lists no network feature` if the text contains `android.permission.INTERNET`; `check` depends on it.
- [x] `androidApp/src/main/AndroidManifest.xml`: `<application android:allowBackup="false" />` (as Sci-Fin's) and nothing else: no permission, no activity, no label, no icon.
- [x] `desktopApp/build.gradle.kts`: plugin `kotlin.jvm`, `jvmToolchain(21)`, depends on `:shared`; no `compose.desktop.application` block (it needs a main window, which the design pass decides).
- [x] Write `AppIdTest`: `// SPEC:R03` `` `R03 the app id is com.hazia.tesoriere` `` asserts `APP_ID == "com.hazia.tesoriere"`.
- [x] Run `./gradlew :shared:desktopTest --tests "com.hazia.tesoriere.AppIdTest"`. Expected: fails with `Unresolved reference 'APP_ID'`.
- [x] Add `AppId.kt` with `const val APP_ID = "com.hazia.tesoriere"`.
- [x] Run `./gradlew :shared:desktopTest :androidApp:verifyNoNetworkPermissionDebug :androidApp:assembleDebug :desktopApp:jar`. Expected: `BUILD SUCCESSFUL`.
- [x] Prove the guard bites: add `<uses-permission android:name="android.permission.INTERNET" />` to the manifest, run `./gradlew :androidApp:verifyNoNetworkPermissionDebug`, expect `FAILED` with the message above; remove the line again.
- [x] Commit all files above: "Scaffold the KMP build: shared, androidApp and desktopApp, no screens (R03, R05, R06, R08, R09)".

### Task 2: Run the tests in CI

**Files:** create `.github/workflows/tests.yml`
**Depends on:** Task 1
**Provides:** the `tests` check on every push and pull request

- [x] Write the workflow, styled as `publish-check.yml`: `on: [push, pull_request]`, `permissions: contents: read`, one job `jvm` on `ubuntu-latest` with `actions/checkout` at the same pinned SHA as `publish-check.yml` (`persist-credentials: false`), `actions/setup-java` (Temurin 21) and `gradle/actions/setup-gradle`, each pinned to a full commit SHA looked up with `gh api repos/<owner>/<action>/git/ref/tags/<tag>`, then `./gradlew :shared:desktopTest :androidApp:verifyNoNetworkPermissionDebug :androidApp:assembleDebug :desktopApp:jar --no-daemon`.
- [x] Run `python tools/publish_check.py .`. Expected: exit 0.
- [x] Commit `.github/workflows/tests.yml`: "CI: run the JVM tests and the no-network check on every push (R43)".
- [x] Open PR 1 (`phase1/scaffold`) with Tasks 1–2. Proof: the PR's checks `scan`, `jvm` and CodeQL are green (`gh pr checks <n>`).

### Task 3: Foundations: model, clock, stored labels, test support

**Files:** create in `shared/src/commonMain/kotlin/com/hazia/tesoriere/model/`: `Money.kt`, `Enums.kt`, `Entities.kt`, `ProfileData.kt`, `StoredLabels.kt`, `InstantMillisSerializer.kt`; `engine/Dates.kt`, `engine/Clock.kt`; `shared/src/jvmCommon/kotlin/com/hazia/tesoriere/engine/SystemClock.kt`; tests `shared/src/desktopTest/kotlin/com/hazia/tesoriere/{TestSupport.kt, Fixture.kt, DatesTest.kt, FreshInstallTest.kt}`
**Depends on:** Task 1
**Provides:** `typealias Money = Long`; `fun Money.ceilDiv(n: Long): Money`; entities `Profile`, `Savings`, `Goal`, `Category(id, profileId, name, icon, planned)`, `RecurringExpense`, `Account`, `Transaction`, `Settings`, `Shift`, `ImportState`, `AppState`, `AppLock`, `CopySchedule`, `TrashItem` (Sci-Fin's fields, minus `Category.spent`, `Category.lastResetMonth` and Settings' appearance fields `theme`, `mode`, `density`, `reduceMotion`, `lowDistraction`, which are the design pass's; plus the feature flags listed under Provisional choices, `RecurringExpense.categoryId: String` and `Transaction.categoryId: String? = null`, the category a sweep row was filed under, answer 2); `data class ProfileData(profile, savings, settings, importState, goals, categories, recurringExpenses, accounts, transactions, shifts, payments = emptyList())` with `ProfileData.fresh(id: String, name: String)`; `interface Clock { fun today(): LocalDate; fun now(): Instant }`; `object StoredLabels` (constants `CORRECTION = "Correction"`, `STARTING_BALANCE = "Starting balance"`, `AUTO_DEPOSIT = "Auto-deposit"`, and the templates `"Toward {0}"`, `"Spent from {0}"`, `"Payment to {0}"`, `"{0} payment"`, as Sci-Fin's `i18n/Stored.kt`, pending answer 4); test helpers `TestClock(today: LocalDate)`, `cents(text: String): Money` (`"42.30"` → `4230`, integer parsing only), `Fixture.profile(...)`
- [x] Write the rules: money and time are already R20; add one rule for the feature switches' storage if the Change-mode review finds R18 needs it, else none. Run speccheck.
- [x] Write the tests: `DatesTest` ports Sci-Fin's date cases that `Dates.kt` covers (`2026-01-31` plus one month clamped is `2026-02-28`; `ymKey()` of `2026-03-31` is `"2026-03"`). `FreshInstallTest`: `// SPEC:R18` `` `R18 a fresh install has Income, Accounts, Savings vs Owed, Science, Overtime and Profiles off` `` asserts each flag of `ProfileData.fresh("p", "Main").settings` and `AppState` is false; `// SPEC:R20` `` `R20 cents reads 42.30 as 4230 with no floating point` ``.
- [x] Run `./gradlew :shared:desktopTest --tests "com.hazia.tesoriere.FreshInstallTest"`. Expected: `Unresolved reference 'ProfileData'`.
- [x] Port the files (Room annotations stay on the entities as Sci-Fin's; add `androidx.room:room-runtime` to `commonMain` for them).
- [x] Run `./gradlew :shared:desktopTest`. Expected: `BUILD SUCCESSFUL`.
- [x] Commit: "Port the model, dates and clock from Sci-Fin model/*.kt, engine/Dates.kt, jvmCommon SystemClock.kt at 2892110".

### Task 4: Ledger, Savings and Goals

**Files:** create `engine/Ledger.kt`, `engine/Writes.kt`, `engine/Goals.kt`, `engine/GoalEditing.kt`; tests `LedgerTest.kt`, `GoalsTest.kt`, `GoalEditingTest.kt`
**Depends on:** Task 3
**Provides:** `sealed class TransactionKey` (`SavingsKey`, `GoalKey`, `CategoryKey`, `RecurringKey`, `AccountKey`, `GoalSpendKey`; `parse(s)`); `data class Movement`; `object Ledger { fun savingsEffect(tx: Transaction): Money; fun logAndMove(d, m: Movement, clock, id): Pair<ProfileData, Transaction>; fun pairEligibility(transactions): Map<String, String>; fun deletePair(d, id, otherId): ProfileData; val PAIR_WINDOW = 48.hours }`; `val ProfileData.savingsAmount: Money`; `object Writes { savingsQuickAdd, savingsDirectEdit, goalQuickAdd, goalSavedEdit }` (Sci-Fin's signatures; `categoryQuickAdd`, `categorySpentEdit` and `goalSpend` are not ported: Task 5 replaces them); `object Goals { derive, rederive, commitmentEnded, otherGoalsMonthlyTotal, frame, sustainability, calendarMonthsUntil }`; `object GoalEditing { save, delete }`
- [x] Write the rules from Sci-Fin §3.1 (Savings, its unset state), §3.2 (goals and categories as labelled portions), §3.6 (the ledger's sign table and the direct edit that logs a delta), §6.1–6.4 (the goal calculator, its non-blocking feasibility note, no-target goals) and §7.3 (pair deletion), each in Tesoriere's words. Run speccheck.
- [x] Port the tests from Sci-Fin's `LedgerTest.kt`, `GoalsTest.kt` and `GoalEditingTest.kt` at `2892110`, dropping cases on categories' stored spent and on goal spends (Task 5 owns them); each test cites its new rule.
- [x] Run `./gradlew :shared:desktopTest --tests "com.hazia.tesoriere.LedgerTest"`. Expected: `Unresolved reference 'Ledger'`.
- [x] Port the four files.
- [x] Run `./gradlew :shared:desktopTest`. Expected: `BUILD SUCCESSFUL`.
- [x] Commit: "Port the ledger, Savings and Goals from Sci-Fin engine/Ledger.kt, Writes.kt, Goals.kt, GoalEditing.kt at 2892110".

### Task 5: Payments: source, parts, derived spent

**Files:** create `payments/Payment.kt`, `payments/Payments.kt`, `payments/Spent.kt`; test `payments/PaymentsTest.kt`, `payments/SpentTest.kt`
**Depends on:** Task 4
**Provides:**
- `sealed interface PaymentSource { data object Savings; data class Goal(val id: String); data class Account(val id: String) }` (serialised as `savings`, `goal:<id>`, `account:<id>`)
- `data class Part(val categoryId: String?, val amount: Money)` (`categoryId` null only for Sci-Fin imports, answer 3)
- `data class BankKeys(val fitid: String?, val synKey: String)` (`synKey` is Sci-Fin's `syn:date|amount|description`)
- `data class ReceiptLine(val name: String, val pack: String?, val quantity: Int, val pricePaid: Money, val chatelaineCategoryId: String, val chatelaineCategoryName: String, val categoryId: String)` (`quantity` type provisional, answer 1)
- `data class Payment(val id: String, val profileId: String, val date: LocalDate, val loggedAt: Instant, val total: Money, val source: PaymentSource, val payee: String?, val parts: List<Part>, val receiptId: String? = null, val receiptLines: List<ReceiptLine> = emptyList(), val bankKeys: BankKeys? = null)` (R21)
- `data class PaymentDraft(val date: LocalDate, val total: Money, val source: PaymentSource, val payee: String?, val parts: List<Part>)`
- `object Payments { fun remainder(draft: PaymentDraft): Money; fun canSave(d: ProfileData, draft: PaymentDraft): Boolean; fun record(d: ProfileData, draft: PaymentDraft, clock: Clock, id: String): ProfileData; fun edit(d: ProfileData, paymentId: String, draft: PaymentDraft): ProfileData; fun remove(d: ProfileData, paymentId: String): ProfileData }` (`remove` reverses the source effect; the Trash in Task 18 calls it)
- `object Spent { fun of(d: ProfileData, categoryId: String, ym: String): Money; fun adjust(d: ProfileData, categoryId: String, ym: String, newValue: Money, clock: Clock, id: String): ProfileData }` (an adjustment is a ledger `cat:<id>` row labelled `StoredLabels.CORRECTION`, as Sci-Fin's direct edit; it moves Savings as Sci-Fin's did). From Task 7 on, `Spent.of` also adds the recurring sweep rows filed under the category (answer 2).
- [x] Write the rules for the source effects: Savings source lowers Savings by the total; Goal source lowers the Goal's saved and leaves Savings, at most what it holds (answer 6); Account source raises the account's balance and leaves Savings (R22); editing a payment re-applies its source; spent is parts plus adjustments by the payment's date (R25). Run speccheck.
- [x] Write the tests, each with its `// SPEC:` line:
  - `` `R23 a 42.30 payment with parts 30.00 and 12.00 leaves 0.30 and cannot be saved` ``: `remainder == 30L`, `canSave == false`; adding a 0.30 part gives `remainder == 0L`, `canSave == true`.
  - `` `R22 a 40.00 receipt charged to a card adds its parts to spent and 40.00 to the card and leaves Savings` ``: parts Groceries 25.00 and Household 15.00, card balance 0 → 4000, Savings unchanged, `Spent.of` 2500 and 1500.
  - `` `R24 a hand-logged payment saves with two parts in two categories` ``.
  - `` `R25 re-filing a payment's parts changes both categories' spent for its month and writes no transaction` ``: `transactions.size` unchanged after `edit`.
  - `` `R25 an adjustment counts in its month only` ``.
  - `` `R20 a payment dated 2026-03-31 counts in March and not in April` ``.
  - `` `a Savings payment lowers Savings by its total` ``, `` `a Goal payment lowers the Goal and leaves Savings` ``, `` `a Goal payment above what the Goal holds cannot be saved` `` (answer 6).
- [x] Run `./gradlew :shared:desktopTest --tests "com.hazia.tesoriere.payments.PaymentsTest"`. Expected: `Unresolved reference 'Payments'`.
- [x] Write the three files.
- [x] Run `./gradlew :shared:desktopTest`. Expected: `BUILD SUCCESSFUL`.
- [x] Commit: "Payments with a source and parts; spent derived per month (R20–R25)".

### Task 6: Categories, plan against spent

**Files:** create `engine/CategoryEditing.kt`, `engine/Categories.kt`; test `CategoryEditingTest.kt`
**Depends on:** Task 5
**Provides:** `object CategoryEditing { data class Draft(id, name, icon, planned); fun save(d, draft, clock, ids): ProfileData }` (no `spent` in the draft; a change of spent goes through `Spent.adjust`); `data class CategoryMonth(val categoryId: String, val planned: Money, val spent: Money)`; `object Categories { fun month(d: ProfileData, ym: String): List<CategoryMonth> }`
- [x] Write the rule from Sci-Fin §4.3 (Budget: categories with planned and spent), adapted to R25. Run speccheck.
- [x] Port `CategoryEditingTest.kt`; add `` `a category planned 300.00 with payments of 320.00 in March reads planned 30000 and spent 32000` `` (figures only; how over-plan looks is R10's and the design pass's).
- [x] Run the class; expect `Unresolved reference 'Categories'`. Port and write the two files. Run `./gradlew :shared:desktopTest`; expect `BUILD SUCCESSFUL`.
- [x] Commit: "Port category editing from Sci-Fin engine/CategoryEditing.kt at 2892110; plan against derived spent".
- [x] Open PR 2 (`phase1/money-core`) with Tasks 3–6.

### Task 7: Recurring expenses, sweep, threshold note, reminder dates

**Files:** create `engine/Recurring.kt`, `engine/Threshold.kt`, `engine/Reminders.kt`; tests `RecurringTest.kt`, `RecurringAuditTest.kt`, `ThresholdTest.kt`, `RemindersTest.kt`
**Depends on:** Task 6
**Provides:** `object Recurring` with Sci-Fin's functions (`occurrenceDatesInMonth`, `sweepAmountForMonth`, `scheduledTotal`, `nextOccurrenceAfter`, `advanceDueDates`, `derivePlan`, `create`, `edit`, `applyReconcile`, `reversalAmount`, `applyReversal`, `delete`, `sweepOccurrences`); `object Threshold { fun recurringNote(d, today): ThresholdNote? }` (a code and its figures, no text); `object Reminders { fun fireDate(e): LocalDate?; fun schedule(d): List<ReminderEntry>; fun nextImportReminder(d, from): LocalDate?; fun nextNewMonthFire(now: LocalDateTime): LocalDateTime }` (`ReminderEntry` holds ids and dates, no body text; `ReminderRegistration` and the payday body are not ported). `Recurring.create` and `Recurring.edit` refuse a draft with no `categoryId` (`require`, so a caller's Save stays off: `fun canSave(d: ProfileData, draft: RecurringExpense): Boolean`); every row `Recurring` writes (sweep, apportioned share, reconciliation, reversal, restore) carries the expense's `categoryId` at that moment; `Spent.of` adds those rows by their date.
- [x] Write the rules from Sci-Fin §3.5 and §3.11 (the anchor chain, cadences, date modes, apportioned share, end date, reminders' lead days 1, 3, 7, 14). Add the owner rule from answer 2 (every recurring expense has a category, picked or created on the spot), and amend R21 and R25 so a sweep row filed under a category counts in spent without being a payment. Run speccheck.
- [x] Port the four test classes from `2892110`, dropping wording assertions, and add:
  - `` `a recurring expense cannot be saved without a category` ``.
  - `` `a 60.00 monthly expense under Phone adds 60.00 to Phone's spent in each month it sweeps` ``.
  - `` `a yearly 600.00 expense sweeps a 50.00 share into its category each month` ``.
  - `` `a reversal lowers the category's spent in the reversal's month` ``.
  - `` `changing an expense's category files later sweeps under the new one and leaves past months` `` (as R34).
- [x] Run `./gradlew :shared:desktopTest --tests "com.hazia.tesoriere.RecurringTest"`; expect `Unresolved reference 'Recurring'`. Port the three files. Run the suite; expect `BUILD SUCCESSFUL`.
- [x] Commit: "Port recurring expenses, threshold and reminder dates from Sci-Fin engine/Recurring.kt, Threshold.kt, Reminders.kt at 2892110".

### Task 8: New Month cycle and catch-up

**Files:** create `engine/NewMonth.kt`; tests `NewMonthTest.kt`, `CatchUpAuditTest.kt`
**Depends on:** Task 7
**Provides:** `object NewMonth { fun processMonth(d, monthDate, clock, ids): Pair<ProfileData, MonthResult>; fun runCatchUp(d, clock, ids): Pair<ProfileData, CatchUpSummary?>; fun persistedSummary(s: Settings): CatchUpSummary?; fun dismissed(s: Settings): Settings; fun paysOffAtTerm(a: Account): Boolean }`; `data class Ended(val expenseId: String, val kind: EndedKind)` (a code in place of Sci-Fin's note text)
- [x] Write the rules from Sci-Fin §3.9, minus the category reset (R25 makes it unnecessary). Run speccheck.
- [x] Port the two test classes; replace category-reset assertions with `` `a new month starts every category's spent at 0 with no write` `` (`Spent.of` for the new month is 0 and `categories` is unchanged).
- [x] Run the class; expect `Unresolved reference 'NewMonth'`. Port. Run the suite; expect `BUILD SUCCESSFUL`.
- [x] Commit: "Port the New Month cycle from Sci-Fin engine/NewMonth.kt at 2892110, without the category reset (R25)".

### Task 9: Income, salaried and hourly

**Files:** create `engine/Income.kt`, `engine/Hourly.kt`; tests `IncomeTest.kt`, `HourlyIncomeTest.kt`
**Depends on:** Task 8
**Provides:** `object Income` (`receivedThisMonth`, `nextOccurrence`, `mostRecentlyPassedAnchor`, `runCatchUp`, `noIncomeLoggedDays`, `setEnabled`, `setAutoDeposit`, `setCadence`) and `object Hourly` (`isHourly`, `manualPayday`, `gross`, `pending`, `duePayday`, `learnedRatio`, `estimate`, `logShift`, `editShift`, `removeShift`, `confirmPayday`, `nothingThisTime`, `settleOnSwitch`, `setType`, `salariedPaydayToLog`), Sci-Fin's signatures
- [x] Write the rules from Sci-Fin §3.3 and §3.10; Income starts off (R18). Run speccheck.
- [x] Port the two test classes. Run one; expect `Unresolved reference 'Income'`. Port. Run the suite; expect `BUILD SUCCESSFUL`.
- [x] Commit: "Port Income from Sci-Fin engine/Income.kt and Hourly.kt at 2892110".

### Task 10: Credit and Loan accounts, payoff calculators

**Files:** create `engine/Accounts.kt`, `engine/AccountEditing.kt`; test `AccountsTest.kt`
**Depends on:** Task 9
**Provides:** `object Accounts` (`loanMath`, `saveForItGoal`, `getLoan`, `payoffAtFixedPayment`, `payoffAtMinimum`, `commitFixedPayment`, `balanceEdit`, `pairedOutflowDefault`, `quickAdd(d, accountId, amount, direction: Direction, payee, pairSavings, clock, date, ids)` with `Direction { PAYMENT, INCREASE }`, `loanInputsComplete`, `retype`, `finished`, `deleteCascade`, `retypeToCreditCascade`, `retypeNeedsCascade`); `object AccountEditing { save, fresh }`. A charge to a card is a payment with an Account source (Task 5), so `Direction.CHARGE` is not ported. `monthsLabel` (wording) is not ported.
- [x] Write the rules from Sci-Fin §7.1, §7.2, §9.1 and §9.2, with R22 replacing the charge. Accounts start off (R18). Run speccheck.
- [x] Port `AccountsTest.kt`; replace charge cases with `` `R22 a charge is a payment from the card and counts in its categories` ``.
- [x] Run; expect `Unresolved reference 'Accounts'`. Port. Run the suite; expect `BUILD SUCCESSFUL`.
- [x] Commit: "Port Credit and Loan accounts from Sci-Fin engine/Accounts.kt and AccountEditing.kt at 2892110; charges become payments (R22)".

### Task 11: Reports

**Files:** create `engine/Reports.kt`; test `ReportsTest.kt`
**Depends on:** Task 10
**Provides:** `object Reports { fun ageOfMoney(d, asOf): Int; fun ageOfMoneyTrend(d, today, months = 6): List<MonthPoint>; fun coverageDaysOrNull(d, today): Int?; fun spendingComposition(d, today): SpendingComposition; fun savingsVsOwedNow(d): Money; fun savingsVsOwedTrend(d, today, months = 6): List<MonthPoint>; fun incomeVsExpenses(d, today, months = 6): List<IncomeExpensePoint>? }`. Savings outflows are ledger rows plus payments with a Savings source; Spending is composed from parts (a split payment counts in each of its categories); Income vs Expenses counts payments and sweeps as expenses; Spending counts each sweep row under the category it was filed under (answer 2).
- [x] Write the rules from Sci-Fin §5.1–5.4 with the payment model. Run speccheck.
- [x] Port `ReportsTest.kt`; add `` `a split payment of 42.30 counts 30.00 in Groceries and 12.30 in Household in Spending` ``.
- [x] Run; expect `Unresolved reference 'Reports'`. Port. Run the suite; expect `BUILD SUCCESSFUL`.
- [x] Commit: "Port reports from Sci-Fin engine/Reports.kt at 2892110, reading payments and their parts".

### Task 12: Overtime calculator

**Files:** create `engine/TimeWorth.kt`; test `TimeWorthTest.kt`
**Depends on:** Task 3
**Provides:** `object TimeWorth { fun monthlyEquivalent(s: Settings): Money?; fun prefillRate(s: Settings, expectedHours: Double): Money?; fun worth(rate: Money, hours: Double): Pair<Money, Money> }`
- [x] Write the rule from Sci-Fin §10.2; it starts off (R18). Run speccheck.
- [x] Port `TimeWorthTest.kt`; run, expect `Unresolved reference 'TimeWorth'`; port; run the suite, expect `BUILD SUCCESSFUL`.
- [x] Commit: "Port the overtime calculator from Sci-Fin engine/TimeWorth.kt at 2892110".

### Task 13: Statement import, CSV and OFX

**Files:** create `statements/StatementImport.kt`; tests `statements/StatementImportTest.kt`, `statements/StatementHeaderTest.kt`; fixtures `shared/src/desktopTest/resources/statements/{march.ofx, march.csv, april.ofx, italian-semicolon.csv, no-header.csv}`
**Depends on:** Task 11
**Provides:** `data class BankRow(val date: LocalDate, val amount: Money, val description: String, val fitid: String?)` (signed: negative is money out); `enum class RowStatus { READY, INCOMING, DUPLICATE, RECURRING, PAIR }`; `data class ReviewRow(val row: BankRow, val keys: BankKeys, val payee: String, val status: RowStatus, val include: Boolean, val draft: PaymentDraft?, val payoffAccountId: String?, val pairPaymentId: String?)`; `object StatementImport { fun amount(raw: String?): Money?; fun date(raw: String?): LocalDate?; fun parseCsv(text: String): List<BankRow>; fun parseOfx(text: String): List<BankRow>; fun review(d: ProfileData, rows: List<BankRow>, today: LocalDate): List<ReviewRow>; fun canConfirm(d: ProfileData, rows: List<ReviewRow>): Boolean; fun confirmSummary(rows: List<ReviewRow>): ConfirmSummary; fun confirm(d: ProfileData, rows: List<ReviewRow>, clock: Clock, ids: () -> String): ProfileData }`. `amount` parses with integer arithmetic only (R20). Duplicates are checked against `ImportState.importedKeys` and every payment's `bankKeys` (R26). `PAIR` is filled in by Task 17.
- [x] Write the rules from Sci-Fin §4.3 (formats, headers, day-first dates, the review, payee rules), with R24's split and R26's keys. Run speccheck.
- [x] Write the fixtures (synthetic payees such as `POS MERCATO VERDE 0412`), then the tests:
  - `` `R26 the same OFX statement twice records nothing the second time` ``: second `review` has every row `DUPLICATE`, `include == false`.
  - `` `R26 a CSV export of the same period records nothing after the OFX` ``.
  - `` `R26 a payee filed under a category once is pre-filled next time` ``.
  - `` `R24 a bank row saves with two parts in two categories` ``.
  - `` `amounts parse to whole cents` ``: `"1.234,56"` → `123456`, `"1,234.56"` → `123456`, `"(12,40)"` → `-1240`, `"12,40-"` → `-1240`, `"0,5"` → `50`, `"12"` → `1200`, `""` → `null`.
  - `` `confirm stays off while an included outflow has parts that do not add up` `` (R23).
  - Port Sci-Fin's header and date cases from `ImportHeaderTest.kt` and the import half of `ImportBackupTest.kt`.
- [x] Run `./gradlew :shared:desktopTest --tests "com.hazia.tesoriere.statements.StatementImportTest"`; expect `Unresolved reference 'StatementImport'`. Port from `engine/Import.kt`. Run the suite; expect `BUILD SUCCESSFUL`.
- [x] Commit: "Port statement import from Sci-Fin engine/Import.kt at 2892110: integer amounts, payments with parts, bank keys (R24, R26)".
- [x] Open PR 3 (`phase1/cycle-and-import`) with Tasks 7–13.

### Task 14: Receipt review, category links, a receipt's source

**Files:** create `receipts/ReceiptFile.kt`, `receipts/ReceiptSettings.kt`, `receipts/ReceiptReview.kt`; test `receipts/ReceiptReviewTest.kt`
**Depends on:** Task 13
**Provides:**
- `data class ReceiptFile(val formatVersion: Int, val receiptId: String, val store: String, val date: LocalDate, val currency: String, val totalPaid: Money, val lines: List<ReceiptFileLine>)` and `data class ReceiptFileLine(val name: String, val pack: String?, val quantity: Int, val pricePaid: Money, val categoryId: String, val categoryName: String)`: the fields of Chatelaine's spec, rule 123, in memory
- `data class ReceiptSettings(val profileId: String, val folder: String?, val pickup: PickupMode = PickupMode.ON_OPEN, val recordedReceiptIds: List<String> = emptyList(), val categoryLinks: Map<String, String> = emptyMap(), val storeSources: Map<String, String> = emptyMap(), val storeLinks: Map<String, String> = emptyMap())`; `enum class PickupMode { ON_OPEN, DAILY_CHECK }`; `AppState.receiptProfileId: String?` (R28); `ProfileData.receiptSettings: ReceiptSettings?`
- `data class ReceiptReview(val file: ReceiptFile, val source: PaymentSource, val lineCategories: List<String?>, val newLinks: Map<String, String>, val addedCategories: List<Category>)`
- `sealed interface ReviewNote { data class NamesDiffer(val chatelaineId: String); data class RenameInChatelaine(val chatelaineId: String, val tesoriereCategoryId: String); data class Unlinked(val chatelaineId: String) }`
- `object Receipts { fun open(d: ProfileData, file: ReceiptFile): ReceiptReview; fun moveLine(r: ReceiptReview, index: Int, categoryId: String): ReceiptReview; fun link(r: ReceiptReview, chatelaineId: String, categoryId: String): ReceiptReview; fun addAsNew(r: ReceiptReview, chatelaineId: String, newCategoryId: String, profileId: String): ReceiptReview; fun setSource(r: ReceiptReview, source: PaymentSource): ReceiptReview; fun notes(d: ProfileData, r: ReceiptReview): List<ReviewNote>; fun parts(r: ReceiptReview): List<Part>; fun canConfirm(d: ProfileData, r: ReceiptReview): Boolean; fun hasChanges(r: ReceiptReview): Boolean; fun confirm(d: ProfileData, r: ReceiptReview, clock: Clock, id: String): ProfileData }`
- [x] Write the rules that R28 and R31–R35 leave to the engine (a line moved stays for that receipt only; the payment holds every line; confirm records the receipt id). Run speccheck.
- [x] Write the tests:
  - `` `R31 five lines in two categories record one payment of the total with two parts` ``; `` `R31 moving one line to a third category gives three parts and changes no link` ``; `` `R31 closing the review leaves no payment` `` (`d` is unchanged when `confirm` is not called).
  - `` `R32 Pulizia links to Tesoriere's pulizia ignoring capitals` ``; `` `R32 the same id renamed Pulizie stays linked and gives NamesDiffer` ``; `` `R32 a new category with no equal name keeps Confirm off until added or linked` ``; `` `R32 linking an existing category gives RenameInChatelaine` ``.
  - `` `R33 a review that added a category has changes; not confirming keeps no category and no link` ``.
  - `` `R34 after relinking Snack to Groceries, last month's Eating out spent is unchanged and the next receipt files Snack under Groceries` ``.
  - `` `R35 the first receipt from a store opens with Savings; after confirming with a card, the next opens with the card` ``.
  - `` `R28 receipts are recorded only in the receipt Profile` ``.
  - `` `R21 a recorded receipt payment holds every line` ``.
- [x] Run `./gradlew :shared:desktopTest --tests "com.hazia.tesoriere.receipts.ReceiptReviewTest"`; expect `Unresolved reference 'Receipts'`. Write the three files. Run the suite; expect `BUILD SUCCESSFUL`.
- [x] Commit: "Receipt review, category links and a receipt's source (R21, R28, R31–R35)".

### Task 15: Picking up receipt files

**Files:** create `receipts/ReceiptFolder.kt`, `receipts/ReceiptPickup.kt`, `shared/src/jvmCommon/kotlin/com/hazia/tesoriere/receipts/FileReceiptFolder.kt`; test `receipts/ReceiptPickupTest.kt`
**Depends on:** Task 14
**Provides:** `interface ReceiptFolder { fun names(): List<String>; fun read(name: String): ByteArray? }` (read only, R27); `class FileReceiptFolder(dir: java.io.File) : ReceiptFolder`; `sealed interface ParseResult { data class Ok(val file: ReceiptFile); data class NewerFormat(val version: Int); data object Unreadable }`; `sealed interface Refusal { data class NewerFormat(val version: Int); data class OtherCurrency(val file: String, val profile: String); data object Unreadable }`; `data class Pickup(val ready: List<ReceiptFile>, val refused: List<Pair<String, Refusal>>)`; `object ReceiptPickup { const val HIGHEST_FORMAT = 1; fun scan(d: ProfileData, folder: ReceiptFolder, parse: (ByteArray) -> ParseResult): Pickup; fun waiting(d: ProfileData, folder: ReceiptFolder, parse: (ByteArray) -> ParseResult): Int }`
- [x] Write the rules R29 and R30 leave to the engine (how a new file is told from a recorded one; a duplicate id in one scan). Run speccheck.
- [x] Write the tests with an in-memory folder and a fake `parse`:
  - `` `R29 three new files give three receipts to review and record nothing` ``.
  - `` `R30 a recorded receipt id is not shown again` ``; `` `R30 format version 2 is refused naming version 2` ``; `` `R30 a USD receipt in a EUR Profile is refused naming both` ``; `` `R30 an unreadable file is refused` ``; each also asserts `d` unchanged.
  - `` `a receipt id twice in one scan is offered once` ``.
  - `` `R27 the receipt folder offers no way to write` ``: `ReceiptFolder::class.java.declaredMethods.map { it.name }.toSet() == setOf("names", "read")`.
  - `` `FileReceiptFolder lists and reads a temp folder and leaves its files in place` ``.
- [x] Run the class; expect `Unresolved reference 'ReceiptPickup'`. Write the files. Run the suite; expect `BUILD SUCCESSFUL`.
- [x] Commit: "Pick up receipt files from a read-only folder; refusal reasons (R27, R29, R30)".

### Task 16: Receipt file parser and fixtures (waits on answer 1)

**Files:** create `receipts/ReceiptFileFormat.kt`; test `receipts/ReceiptFileFormatTest.kt`; fixtures `shared/src/desktopTest/resources/receipts/` (one file per rule-123 field, one per R30 case)
**Depends on:** Task 15, and the encoding added to Chatelaine's spec, rule 123
**Provides:** `object ReceiptFileFormat { fun parse(bytes: ByteArray): ParseResult }`, passed to `ReceiptPickup.scan`
- [x] Write the tests, each citing Chatelaine's spec, rule 123, field by field in its comment (`// SPEC:R27 · Chatelaine's spec, rule 123: total paid`) (R27, R43): a file missing each field is `Unreadable`; `format version` above `HIGHEST_FORMAT` gives `NewerFormat`; a total that is not the sum of the lines is `Unreadable`; a file with no `pack` on a line reads `pack == null`; a well-formed file reads to the expected `ReceiptFile`.
- [x] Run; expect `Unresolved reference 'ReceiptFileFormat'`. Write the parser with kotlinx-serialization. Run the suite; expect `BUILD SUCCESSFUL`.
- [x] Commit: "Parse Chatelaine receipt files (R27, R30)".

### Task 17: Pairing receipts and bank rows

**Files:** create `pairing/Pairing.kt`; test `pairing/PairingTest.kt`; change `statements/StatementImport.kt` (`review` marks `PAIR`)
**Depends on:** Task 15
**Provides:** `const val PAIR_TOLERANCE: Money = 50`; `const val PAIR_DAYS_AFTER = 3`; `enum class Match { EXACT, WITH_DIFFERENCE }`; `object Pairing { fun match(receiptDate: LocalDate, receiptTotal: Money, bank: BankRow): Match?; fun candidates(d: ProfileData, store: String, receiptDate: LocalDate, receiptTotal: Money, rows: List<BankRow>): List<Pair<BankRow, Match>>; fun pairBankWithPayment(d: ProfileData, paymentId: String, row: ReviewRow, differenceCategoryId: String?): ProfileData; fun pairReceiptWithPayment(d: ProfileData, paymentId: String, review: ReceiptReview, differenceCategoryId: String?, clock: Clock): ProfileData; fun differencePart(receiptTotal: Money, bankAmount: Money): Money; fun canConfirmPair(difference: Money, differenceCategoryId: String?): Boolean }`. Pairing by hand (R40) uses the same two `pair…` functions with no `match` check. Both record a store link (R36) the first time a store is paired.
- [x] Write the rules R36–R40 leave to the engine (which payee text the store link keeps; the negative difference, answer 5). Run speccheck.
- [x] Write the tests:
  - One per row of R37's table: equal totals same day and 3 days after → `EXACT`; 2 days before → `null`; 4 days after → `null`; differ by 0.50 → `WITH_DIFFERENCE`; by 0.51 → `null`.
  - `` `R38 a 42.30 receipt then its bank row leaves one payment of 42.30 with bankKeys` ``: the bank row reviews as `PAIR`, `include == false`; after pairing, `payments.size == 1`.
  - `` `R38 a bank row filed under Groceries then its receipt leaves one payment with Groceries 30.00 and Household 12.30, dated the receipt's day, keeping bankKeys` ``.
  - `` `R39 a 42.10 receipt with a 42.30 bank row records 42.30 with a 0.20 part, confirm off until filed` ``.
  - `` `R40 a 40.00 receipt and a 41.20 bank row paired by hand give 41.20 with a 1.20 part` ``.
  - `` `R36 after pairing Esselunga with POS ESSELUNGA MI 0423, the next Esselunga receipt is suggested only with rows matching that payee` `` (synthetic store and payee, as in R36's example).
  - `` `R37 no pair is recorded without a pair call` `` (`review` alone changes nothing).
  - `` `a bank amount 0.20 below the receipt gives a -0.20 part` `` (answer 5).
- [x] Run `./gradlew :shared:desktopTest --tests "com.hazia.tesoriere.pairing.PairingTest"`; expect `Unresolved reference 'Pairing'`. Write it. Run the suite; expect `BUILD SUCCESSFUL`.
- [x] Commit: "Pair receipts with bank rows: rule, first-arrived, difference part, by hand, store links (R36–R40)".

### Task 18: Trash, with payments and linked categories

**Files:** create `engine/Trash.kt`; test `TrashTest.kt`
**Depends on:** Task 17
**Provides:** `object Trash` with Sci-Fin's functions (`encode`, `decode`, `goesOn`, `expired`, `warnDue`, `deleteGoal`, `deleteCategory`, `deleteExpense`, `deleteAccount`, `deletePair`, `restore`, `moneyMoved`; `KEPT_DAYS = 30`, `WARN_DAYS = 20`) plus `fun deletePayment(d: ProfileData, id: String): Pair<ProfileData, TrashPayload>?`; `TrashPayload` gains `payments: List<Payment>` and `categoryLinks: Map<String, String>`
- [x] Write the rules from Sci-Fin §3.6's Trash (30 days, the 20-day notice) with R41 and R42. Run speccheck.
- [x] Port `TrashTest.kt`; add:
  - `` `R41 a deleted receipt payment's file is not offered again` `` (`recordedReceiptIds` keeps the id; `ReceiptPickup.scan` does not offer it).
  - `` `R41 restoring it brings back its parts and its bankKeys` ``.
  - `` `R42 after deleting Pulizia, the next receipt with Chatelaine's Pulizia keeps Confirm off` ``.
  - `` `restoring Pulizia brings back its links` `` (provisional choice).
- [x] Run; expect `Unresolved reference 'deletePayment'`. Port and extend. Run the suite; expect `BUILD SUCCESSFUL`.
- [x] Commit: "Port the Trash from Sci-Fin engine/Trash.kt at 2892110; receipt payments and category links (R41, R42)".
- [x] Open PR 4 (`phase1/receipts-and-pairs`) with Tasks 14, 15, 17, 18 (and 16 if answer 1 is settled).

### Task 19: Backup and encrypted backup

**Files:** create `engine/Backup.kt`, `engine/BackupCrypto.kt`, `shared/src/jvmCommon/kotlin/com/hazia/tesoriere/engine/BackupCrypto.jvm.kt`; tests `BackupTest.kt`, `BackupCryptoTest.kt`
**Depends on:** Task 18
**Provides:** `data class BackupFile(val app: String = "tesoriere", val schemaVersion: Int, val exportedAt: String, val activeProfileId: String, val profiles: List<BackupProfile>)` (`BackupProfile` adds `payments` and `receiptSettings`); `object Backup { fun build(...); fun encode(file): String; fun validate(text: String): BackupResult }` (`apply` comes in Task 21); `object BackupCrypto { fun encrypt(plain, password, hint, exportedAt, appTag: String = "tesoriere"): String; fun locked(text): LockedBackup?; fun decrypt(text, password): Opened }` with `appTag` in the associated data, so Task 20 can open Sci-Fin's files (`"sci-fin"`). `passwordProblem` returns a code, not text.
- [x] Write the rules from Sci-Fin §4.7 (one JSON file, every Profile, replace not merge, a newer file refused whole, password and hint), for Tesoriere's own file. Run speccheck.
- [x] Port the backup half of `ImportBackupTest.kt` and `BackupCryptoTest.kt`; add `` `a backup round-trips payments with their parts, lines and bankKeys` ``.
- [x] Run; expect `Unresolved reference 'Backup'`. Port. Run the suite; expect `BUILD SUCCESSFUL`.
- [x] Commit: "Port backup and its encryption from Sci-Fin engine/Backup.kt, BackupCrypto.kt, jvmCommon BackupCrypto.jvm.kt at 2892110".

### Task 20: Sci-Fin backup import

**Files:** create `engine/SciFinImport.kt`; test `SciFinImportTest.kt`; fixtures `shared/src/desktopTest/resources/scifin-backups/{schema-01.json … schema-10.json, schema-10-encrypted.json, schema-11.json, other-app.json}`
**Depends on:** Task 19
**Provides:** `data class SciFinReview(val profiles: List<SciFinProfileCounts>)` with `SciFinProfileCounts(name, goals, categories, recurringExpenses, accounts, ledgerRows)`; `sealed interface SciFinRead { data class Ok(val review: SciFinReview, val profiles: List<ProfileData>); data class Refused(val reason: SciFinRefusal) }`; `object SciFinImport { const val HIGHEST_SCHEMA = 10; fun read(text: String, password: String?): SciFinRead; fun addTo(existing: List<ProfileData>, read: SciFinRead.Ok, ids: () -> String): List<ProfileData> }`. Mapping: `cat:` rows become payments from Savings with one part, except rows labelled `Correction`, which stay adjustments; `spend:` and card charges become payments per answer 3; past `rec:` rows stay ledger rows with no category; every other row stays a ledger row; each Sci-Fin recurring expense needs a category before Confirm (`fun setExpenseCategory(read: SciFinRead.Ok, expenseId: String, categoryId: String): SciFinRead.Ok`, `fun addCategoryForExpense(read, expenseId, name, newId): SciFinRead.Ok`, `fun canConfirm(read: SciFinRead.Ok): Boolean`), per answer 2; Sci-Fin's `Category.spent` is dropped (R25). Every Sci-Fin Profile gets new ids, so nothing merges into an existing Profile (R19).
- [x] Write the rules R19 leaves to the engine (the mapping above). Run speccheck.
- [x] Write the fixtures: one synthetic Profile per file, with the fields each Sci-Fin schema had (from `data/Migrations.kt`'s history: v2 `onboardingStep`, v3 `trendMonths`, v4 the catch-up fields, v5 without `scale`, v9 `shifts`, `incomeType`, `hourlyRate`, v10 `language`; v1 has no `schemaVersion`). Make `schema-10-encrypted.json` once with Sci-Fin's own `BackupCrypto` at `2892110`, run from a scratch copy in `_scifin-fixture-2026-11-24/` (git-ignored), with a made-up password written in the test.
- [x] Write the tests: `` `R19 every schema 1 to 10 reads with the review's counts` `` (parameterised over the ten files); `` `R19 an encrypted schema-10 file opens with its password` ``; `` `R19 a schema-11 file is refused and nothing is written` ``; `` `R19 two Sci-Fin Profiles arrive as two new Profiles beside an existing one` ``; `` `a file of another app is refused` ``; `` `R25 imported March rows give March's spent as their sum` ``; `` `a Sci-Fin recurring expense keeps Confirm off until it has a category, picked or added` ``.
- [x] Run; expect `Unresolved reference 'SciFinImport'`. Write it. Run the suite; expect `BUILD SUCCESSFUL`.
- [x] Commit: "Read Sci-Fin backups up to schema 10, encrypted or not, from Sci-Fin engine/Backup.kt and BackupCrypto.kt at 2892110 (R19)".

### Task 21: Storage: Room database, repository, Profiles

**Files:** create `data/TesoriereDatabase.kt`, `data/Converters.kt`, `data/Migrations.kt`, `data/ProfileRepository.kt`, `shared/src/androidMain/kotlin/com/hazia/tesoriere/data/TesoriereDatabase.android.kt`, `shared/src/desktopMain/kotlin/com/hazia/tesoriere/data/TesoriereDatabase.desktop.kt`, `shared/schemas/com.hazia.tesoriere.data.TesoriereDatabase/1.json`; change `shared/build.gradle.kts` (KSP, Room compiler, `room.schemaLocation`, sqlite-bundled for desktop and tests, sqlite-framework for Android; Sci-Fin's KSP task ordering), `engine/Backup.kt` (`apply`); tests `SchemaGuardTest.kt`, `SchemaRoundTripTest.kt`, `RepositoryTest.kt`
**Depends on:** Task 20
**Provides:** `const val SCHEMA_VERSION = 1`; `val TESORIERE_MIGRATIONS: Array<Migration>` (empty at 1); `class ProfileRepository(db: TesoriereDatabase) { suspend fun load(profileId: String): ProfileData; suspend fun save(d: ProfileData); suspend fun profiles(): List<Profile>; suspend fun appState(): AppState?; suspend fun createProfile(name: String, id: String): ProfileData; suspend fun switchTo(profileId: String); suspend fun deleteProfile(profileId: String) }`; `suspend fun Backup.apply(db, b, today)`; a `payments` table with `parts`, `receiptLines` and `bankKeys` as JSON columns; a `receipt_settings` table
- [x] Write the rules from Sci-Fin §8 (Profiles: separate pools, switching; off by default, R18) and §12's storage rules (every schema version exported and with a path forward), plus the provisional "schema 1 edited in place until the first install". Run speccheck.
- [x] Write the tests: `SchemaGuardTest` `// SPEC:R43` `` `every schema version up to SCHEMA_VERSION has an exported schema and a migration path` `` (for v in 2..SCHEMA_VERSION a migration `v-1 → v` exists; `shared/schemas/…/v.json` exists for 1..SCHEMA_VERSION); `SchemaRoundTripTest` saves and loads a Profile holding every entity, a split receipt payment with `bankKeys` included, through a bundled-SQLite file in a temp folder; `RepositoryTest` ports Sci-Fin's store cases from `AppStoreTest.kt` and `SettingsStoreTest.kt` and adds `` `R28 Profile B has no receipt folder while A has one` ``.
- [x] Run `./gradlew :shared:desktopTest --tests "com.hazia.tesoriere.SchemaRoundTripTest"`; expect `Unresolved reference 'TesoriereDatabase'`. Port and write the files; run `./gradlew :shared:kspKotlinDesktop` once so `1.json` is written. Run the suite; expect `BUILD SUCCESSFUL`.
- [x] Commit: "Room storage at schema 1, from Sci-Fin data/SciFinDatabase.kt, Converters.kt, Migrations.kt at 2892110; Profiles (R18, R43)".

### Task 22: Migration snapshots and the damaged-file guard

**Files:** create `shared/src/jvmCommon/kotlin/com/hazia/tesoriere/data/Snapshot.kt`, `…/data/Integrity.kt`, `data/DamageNotice.kt`; tests `SnapshotTest.kt`, `IntegrityTest.kt`
**Depends on:** Task 21
**Provides:** `object Snapshot` and `object Integrity`, Sci-Fin's functions; `DamageNotice` as a data class with no text
- [x] Write the rules from Sci-Fin §12 (a snapshot by `VACUUM INTO` before opening at a new version; a store SQLite cannot read is moved aside whole before anything opens it). Run speccheck.
- [x] Port `SnapshotTest.kt` and `IntegrityTest.kt`; run, expect `Unresolved reference 'Snapshot'`; port; run the suite, expect `BUILD SUCCESSFUL`.
- [x] Commit: "Port migration snapshots and the damaged-file guard from Sci-Fin jvmCommon data/Snapshot.kt and Integrity.kt at 2892110".

### Task 23: App lock

**Files:** create `engine/Lock.kt`, `shared/src/jvmCommon/kotlin/com/hazia/tesoriere/engine/Lock.jvm.kt`; test `LockTest.kt`
**Depends on:** Task 3
**Provides:** `enum class LockAfter`; `object Pin { valid, clean, waitAfter, lockFor, matches }`; `fun hintProblem(secret, hint): HintProblem?` (a code); `internal expect fun pbkdf2Sha256(...)`, `randomBytes(...)`
- [x] Write the rules from Sci-Fin §4.7's app lock (PIN length, salted PBKDF2, waits after wrong PINs, hint never the PIN); it starts off (R18). Run speccheck.
- [x] Port the engine cases of `LockTest.kt`; run, expect `Unresolved reference 'Pin'`; port; run the suite, expect `BUILD SUCCESSFUL`.
- [x] Commit: "Port the app lock from Sci-Fin engine/Lock.kt and jvmCommon Lock.jvm.kt at 2892110".

### Task 24: Automatic copy schedule

**Files:** create `engine/AutoCopy.kt`; test `AutoCopyTest.kt`
**Depends on:** Task 21
**Provides:** `enum class CopyEvery { OFF, DAILY, WEEKLY }` (Sci-Fin's tokens); `object AutoCopy { fun due(s: CopySchedule, today: LocalDate): Boolean; fun fileName(today: LocalDate, device: String): String; fun afterSuccess(s: CopySchedule, today: LocalDate): CopySchedule; fun afterFailure(s: CopySchedule, error: CopyError): CopySchedule }` (folder access and key-store sealing are platform work for phase 2)
- [x] Write the rules from Sci-Fin §4.7's automatic copy; it starts off (R18); the weekly backup of R01 is this schedule set to weekly once a folder is chosen. Run speccheck.
- [x] Port the engine cases of `AutoCopyTest.kt` (from Sci-Fin `app/LocalCopies.kt`, `CopyPlace.kt`); run, expect `Unresolved reference 'AutoCopy'`; port; run the suite, expect `BUILD SUCCESSFUL`.
- [x] Commit: "Port the automatic copy schedule from Sci-Fin app/LocalCopies.kt and CopyPlace.kt at 2892110".
- [x] Open PR 5 (`phase1/storage-and-backup`) with Tasks 19–24.

### Task 25: CodeQL covers Kotlin; phase 1 gate

**Files:** none (a report to the owner); `SPEC-history.md` only if the owner asks to record the gate
**Depends on:** Task 24
- [x] Run `gh api repos/haziaferi/Tesoriere/code-scanning/default-setup`. Expected: `"languages"` includes `"java-kotlin"` and `"state": "configured"`. If it does not, tell the owner (default setup's languages are theirs to change), naming what the call returned.
- [x] Run `gh api "repos/haziaferi/Tesoriere/code-scanning/analyses?per_page=5"` and confirm a `java-kotlin` analysis on a phase 1 PR.
- [x] Check R44's phase 1 gate: every level of R43 except the device walk is green on `main` (`gh run list --branch main --limit 5`).

## Proof for the whole plan

- `./gradlew :shared:desktopTest :androidApp:verifyNoNetworkPermissionDebug :androidApp:assembleDebug :desktopApp:jar` ends in `BUILD SUCCESSFUL` on `main` after PR 5.
- `python "<plugin>/skills/project-spec-writer/scripts/speccheck.py" SPEC.md` prints `0 BLOCK, 0 ASK, 0 REPORT`, and every rule added in phase 1 is cited by at least one `// SPEC:Rnn` in `shared/src/desktopTest` (`grep -rho "SPEC:R[0-9]*" shared/src/desktopTest | sort -u` against the rule index).
- Every R43 level but the device walk has tests: engine units (Tasks 4–18), receipt fixtures (Task 16), statement fixtures (Task 13), Sci-Fin backup fixtures (Task 20), migration guard (Task 21), and CI runs them on every pull request (Task 2).
- Each PR's checks `scan`, `jvm` and CodeQL are green; CodeQL analyses Kotlin (Task 25).

## Progress

Commit hashes below are task commits on the PR branches. Each PR was squash-merged and its branch deleted, so `main` holds one commit per PR. The hashes of PRs 1-5 can still be read on GitHub's PR pages. PR 6's task commits were squashed before the first push and were never public. The briefs, diffs and review notes named as `_review-2026-11-24/…` stayed on the builder's machine, outside the repository.

- Tasks 1-2: done, PR 1 squash-merged as 23c6e1e (2026-11-24).
- PR 2 runs in the worktree `.claude/worktrees/money-core`, branch `phase1/money-core` from 23c6e1e.
- Spec for Tasks 3-6: done, commit e227664 (R49-R59 added, R21 changed; new section 6) - speccheck 0 BLOCK, 0 ASK, 0 REPORT.
- Task 3: done, commit 1503db5 - ./gradlew :shared:desktopTest -> BUILD SUCCESSFUL, 8 tests. Plan change: `ProfileData.payments` joins in Task 5, where `Payment` is defined. No feature-switch rule needed: R18 already says which start off.
- Task 4: done, commit 4d3e2d1 - ./gradlew :shared:desktopTest -> BUILD SUCCESSFUL, 52 tests. Plan change: `engine/Income.kt` holds only `receivedThisMonth` for now (Goals.frame and sustainability read it); Task 9 ports the rest. `Ledger.PAIR_WINDOW` sits inside `Ledger`; `logAccountEdit` ported too.
- Task 5: done, commit 997a82b - ./gradlew :shared:desktopTest -> BUILD SUCCESSFUL, 68 tests. Choices: `canSave` takes `editing` so a Goal payment's own total counts as returned; a part of 0.00 or with no category cannot be saved by hand (null only via the Sci-Fin import, Task 20); `Spent.adjust` dates a past month's row on its last day and refuses a month still to come.
- Task 6: done, commit ded7fe6 - ./gradlew :shared:desktopTest :androidApp:verifyNoNetworkPermissionDebug :androidApp:assembleDebug :desktopApp:jar -> BUILD SUCCESSFUL, 72 tests. Category delete not ported here (R42, Task 18).
- Branch review (fresh subagent, 2026-11-24): no Critical. Fixed in 4ab227c with tests: M1 goal checks skip an unset Savings (R49), M2 cat: adjustments pair within one month (R53), L1 zero target has no monthly (R55). Full CI command set -> BUILD SUCCESSFUL, 76 tests; speccheck 0/0/0 (`--base HEAD` flags R49's untouched citing tests, a false positive for an added clause).
- Open, needs the owner: H1, a payment whose source Goal was deleted cannot be undone (`move` finds no Goal) and canSave refuses its source; R58 does not say what happens to a deleted Goal's payments.
- Open, left for later: L2 `Payments.edit` keeps receiptLines whose categories can drift from re-filed parts (receipt tasks 14-17); L3 Sci-Fin's @ColumnInfo defaults were dropped from Entities.kt, harmless while schema 1 is edited in place, revisit with migrations (Task 22).
- H1: owner decided 2026-11-24 "Yes, to Savings, with a dismissable warning"; R54 changed, fixed in 1a26330 with 3 tests; 79 tests pass.
- Gap check before merging PR 2 (2026-11-24): CI green; app lint clean; speccheck --base origin/main 0/0/0. Fixed in a1a65a4: stale ReceiptLine comment, Payment JSON round-trip test; 80 tests. Answer 1 settled: Chatelaine PRs 10 and 11 merged rule 123 (JSON, whole-number quantity); Task 16 is unblocked.
- PR 2: squash-merged on the owner's go-ahead as 9c8824a (2026-11-24), all checks green at a1a65a4.
- PR 3 runs in the same worktree (`.claude/worktrees/money-core`), branch `phase1/cycle-and-import` cut from 9c8824a. Mode: one implementer subagent per task in order (Tasks 11 and 12 together), brief in `_review-2026-11-24/brief-common.md`; proof re-run here after each; one fresh whole-branch review before the PR.
- Task 7: started (implementer subagent).
- Task 7: done, commits 2ecfa6a (spec R60-R69, R21/R25 changed, new section 7) and b39ac7f - ./gradlew :shared:desktopTest -> BUILD SUCCESSFUL, 130 tests (re-run here). speccheck 0/0/0; --base 9c8824a gives 5 BLOCK (R21/R25 citing tests unchanged; still valid, additive change) and 3 ASK (R21, R25, O-R67 wording: confirm with the owner at PR time). Minimal engine/Accounts.kt (balanceEdit, close) for Task 10 to extend. Deferred: 3 RecurringAuditTest cases to Task 8 (catch-up), 3 to Task 10 (account cascades). Owner questions held for the PR: (1) a return on deletion is filed under the expense's current category, even if the sweep it reverses was filed under an earlier one.
- Task 8: started.
- Task 8: done, commits a04f0cf (spec R70-R74, new section 8) and 79b06ee - BUILD SUCCESSFUL, 150 tests (re-run here); speccheck 0/0/0. Income.kt gained CatchUp, nextOccurrence, runCatchUp (minimum for R71). catchUpEnded stores `expenseId<TAB>EndedKind.token`. For the fix round: (a) months to process come only from recurring expenses' lastSweptMonth, so a Profile with none gets no catch-up summary (Sci-Fin used Category.lastResetMonth): restore with a Profile-wide processed-month marker in Settings; (b) store the expense's name in each catchUpEnded line so a deleted expense can still be named.
- Task 9: started.
- Task 9: done, commits 494c20b (spec R75-R84 in a new section 7 Income before Recurring; R69, R71 changed) and 3dbda66 - BUILD SUCCESSFUL, 190 tests (re-run here); speccheck 0/0/0. Added Reminders.nextPaydayFire (dates only). Hours stay Double as Sci-Fin; money from them rounded to Long at once. lastPaydayHandled is set by the app layer, as in Sci-Fin. Fix round: R75-R84's Since and history dates say 2026-11-24 but were written 2026-11-25 (brief corrected from Task 10 on).
- Task 10: started.
- Task 10: done, commits 22e69cb (spec R85-R94, new section 10) and 11cb971 - 213 tests. getLoan and commitFixedPayment take a categoryId (R67); quickAdd refuses an increase on a card (R22); payoff walks keep the balance in Long cents, so interest can differ from Sci-Fin by cents (640.00 at 21.9 % on the minimum: 230.40 against 230.36). Owner question held for the PR: payments charged to a deleted card cannot be re-filed (canSave refuses the missing Account); proposed: treat a deleted Account like a deleted Goal in R54.
- Tasks 11-12: started.
- Tasks 11-12: done, commits 66eca81, 2ec7984 (Reports R95-R101), 5bf372b, 68eb997 (Overtime R102) - 240 tests. incomeVsExpenses returns a list, never null (the caller decides showing). spend: rows left out of Income vs Expenses (answer 3 makes them payments). Fix round: when a deleted Goal's payment moves Savings (R54), log it as a savings ledger row so R95's replay matches Savings. Owner question held: what Spending and Income vs Expenses count (a card paid off from Savings counts twice; Goal contributions and payments from the Goal both count).
- Task 13: started.
- Owner answers 2026-11-25 (for the fix round): (A) Spending and Income vs Expenses count what was spent: every payment's parts by category, whatever its source, plus sweeps; card payoffs and money put into Goals are transfers, left out; nothing counts twice. (B) A return on deleting a recurring expense lowers the category the reversed sweep was filed under. (C) A deleted card works like a deleted Goal: it stays the recorded source; editing or re-filing its payments is allowed after a dismissable warning and moves no balance.
- Task 13: done, commits 8122a45 (spec R103-R108, R26 changed) and 66b6d6f - 267 tests. Fix round adds: money in filed into a Goal (Sci-Fin did; ReviewRow lacks it), and Confirm naming money out and money in apart (Sci-Fin's summary) instead of one signed net.
- Fix round: started (one implementer, items a-i).
- Fix round: done, 15 commits 2437adf..0f36b25 (items A-I) - full CI command set BUILD SUCCESSFUL, 278 tests; speccheck 0/0/0. Signatures changed: Payments.edit(d, id, draft, clock, txId), Payments.remove(d, id, clock, txId); StatementImport.confirmTotal replaced by a summary of count, out and in; Settings.lastMonthProcessed added; ProfileData.fresh takes createdOn.
- Branch review of PR 3: started.
- Branch review of PR 3: verdict not ready. H1 CSV "Value date" read as amount; M1 Savings vs Owed trend drifts after a deleted Account's payment changes; M2 a card's fixed-payment sweep counts again in Spending (answer A: card payoffs are transfers); M3 statement payoff always lowers Savings, against R89's default for a linked Account; M4 catch-up sweeps past months of a bimonthly/yearly expense at the new cycle's share (inherited); L1 Unicode minus / DR suffix lost; L2 duplicate edge cases (spec allows, left); L3 a Loan paid to zero gives no notice; L4 empty name kept as "". Fix round 2: started (all but L2).
- Fix round 2: done, 6eb8aa9..1b6f4d4 (H1, M1-M4, L1, L3, L4) plus a2b5e5c here (currency code in an amount, R104) - full CI command set BUILD SUCCESSFUL, 291 tests; speccheck 0/0/0. Transaction gained cardPayoff (schema 1 edited in place; Task 22 must include it and lastMonthProcessed). L2 left open.
- PR 3 opened: https://github.com/haziaferi/Tesoriere/pull/3 at a2b5e5c, squash; waits on CI, the owner's wording check of R21, R25, R26, R54, O-R67, and the owner's go-ahead.
- Real-world check of R21, R25, R26, R54, O-R67 (2026-11-25): 12 gaps. Builder fixes 7-12 running (Italian headers, whitespace in the synthetic key, payee noise, recurring match by amount and date, negative month after a deletion return, the share in Spending). Owner answers 2026-11-25: (D) per-card switch "charges not logged here": when on, the card's payoff counts as spending under a picked category; (E) the part of a card payment above the charges it clears counts as spending under a picked category; (F) a Loan's payment is a transfer once a payment was charged to that Loan, spending otherwise; (G) a refund is a payment with a negative total and parts: lowers spent, returns money to its source; (H) a Goal short of a payment's total pays all it holds and Savings the rest, after a dismissable warning; (I) a card payoff can come from a Goal, at most what it holds.
- Builder gaps 7-12: done, eb3b9ed..72e3375 - 303 tests (re-run here); speccheck 0/0/0. Leftovers for the next round: the name match still marks a card's payoff row RECURRING (amount match already leaves card-linked expenses out); both matches can use a due date before the expense existed. Owner-answer round (D-I): started.
- 2026-11-25 Builder gaps 7-12: done — commits eb3b9ed..72e3375 (Italian headers, key spacing, payee rule names, recurring amount match, spec notes).
- 2026-11-25 Owner-answer round (D-K): done — commits 5ca7ff0..7230cfb, R109 and R110 added — full proof (--rerun-tasks) → BUILD SUCCESSFUL, tests=331 failed=0; speccheck 0/0/0. Pushed to PR 3.
- PR 3 open for the owner: refund sign vs answer 5's negative difference part (needed before pairing, PR 4); F covers only the linked recurring payment; E counts every upward card edit as fees; K has no creation day.
- 2026-11-25 Owner rulings 1-4 (difference part sign, hand Loan payment, fees or correction, creation day): done — commits b7d8d07..641af42 — full proof (--rerun-tasks) → BUILD SUCCESSFUL, tests=338 failed=0; speccheck 0/0/0. Pushed to PR 3.
- PR 3 open for the owner: a hand Loan payment's category (refused with none); fees-or-correction asked also on a charges-not-logged card.
- 2026-11-25 Owner answers (Loan category, no fees prompt on a charges-not-logged card): done — commits 88664ef..1ac816c — full proof (--rerun-tasks) → BUILD SUCCESSFUL, tests=341 failed=0; speccheck 0/0/0. Pushed to PR 3. Nothing open for the owner but the rule wording and the merge.
- 2026-11-25 Owner confirmed the PR 3 rule wording; O-R67 restated (linked rows moved to an R87 table) and R110 shortened — commit ab3f6f5 — full proof → BUILD SUCCESSFUL, tests=341 failed=0; speccheck 0/0/0. Pushed. PR 3 waits on CI and the owner's merge go-ahead.
- 2026-11-25 Pre-merge review of 1b6f4d4..ab3f6f5: H1, H2, M1, L1, L2, L5 fixed, plan's confirmTotal line corrected, spec migration notes corrected (schema 1 in place, no migration); owner answer M2 → R111 undo of an Account quick-add — commits 99a3031..758d84f. Scoped re-review: one regression (share rows as paid bills) fixed with `Transaction.share`, plus 3 Lows — e4d3e6f..f9c357a. Full proof (--rerun-tasks) → BUILD SUCCESSFUL, tests=356 failed=0; speccheck 0/0/0. Pushed. Left by design: L3 (pairing groups by category), L4, L6, canConfirm cost.
- 2026-11-25 PR 3 squash-merged on the owner's go-ahead as 05da060 (head f9c357a, all 7 checks green). Tasks 7-13 done. Next: PR 4 (Tasks 14-18).
- 2026-11-25 PR 4 started: branch phase1/receipts-and-pairs from 05da060 in the money-core worktree. Task 16 unblocked (Chatelaine rule 123 merged: JSON key `format`, temp names not ending in .json).
- Owner answers for PR 4: a category deleted while recurring expenses use it moves them to a picked category in the same step (past rows stay); past spending under a deleted category shows under its name marked deleted while in the Trash, then Uncategorised, totals unchanged; a restore is refused with a reason when rows were written against the deleted item since, else restores exactly.
- Builder choices for PR 4: zero-sum category parts are dropped from parts but kept in receiptLines (R23); receipt confirm goes through Payments.record (notices, fromSavings); pairing marks Part.difference; a money-in bank row never pairs with a receipt; only `*.json` names are picked up.
- 2026-11-25 Tasks 14-16: built — commits 934e2d3..cb34a7a, rules R112-R117 — implementer's proof BUILD SUCCESSFUL, tests=411. Task review running.
- Owner answers (Tasks 14-16): any change in a receipt review (moved line, source, link, added category) warns before close (R33/R114); an unlinked Chatelaine category whose lines are all moved by hand does not block Confirm (R32/R115). Builder: a number written in quotes reads as that number (R117).
- 2026-11-25 Tasks 14-16 review: matches the plan; High (deep JSON nesting crashes parse/scan), 2 Medium (relink leaves lines behind; zero-total or negative-line files wait forever), Lows (lenient parsing incl. quoted numbers, now refused; flaky file-order test), 3 test gaps. Fix round 1 started with owner answers A-B. Left for Task 21: receipt Profile judged from receiptSettings.folder, not AppState.receiptProfileId.
- 2026-11-25 Tasks 14-16 fix round 1: done — commits 87178ac..4f0b7a6 — full proof (--rerun-tasks) → BUILD SUCCESSFUL, tests=428 failed=0; speccheck 0/0/0. Scoped re-review running.
- 2026-11-25 Tasks 14-16: done — commits 934e2d3..b83a9b2 (review fixes and 4 Lows from the scoped re-review closed) — desktopTest (--rerun-tasks) → tests=433 failed=0; speccheck 0/0/0. Task 17 started.
- 2026-11-25 Task 17: built — commits 7a7dafe..1ee1dda, rules R118-R120, R107 changed — tests=454. Review: matches the plan; High (a row paired by hand during an open review recorded again on Confirm), Medium (oldest-first can name the wrong row), Lows. Owner answer: store links rank, never hide. Fix round started.
- Owner question (2026-11-25): a screen of the stores most visited and most spent at. Engine side would be a Reports function by store; screens are later.
- 2026-11-25 Task 17 fix round 1: done — commits df0d4b4..b8bac00 — full proof (--rerun-tasks) → BUILD SUCCESSFUL, tests=465 failed=0; speccheck 0/0/0. Scoped re-review: all fixed; new Medium (one-at-a-time assignment can leave a real pair unnamed) and 2 Lows (old confirmSummary; ticked identical duplicate can't be recorded). Fix round 2 started.
- 2026-11-25 Task 17 fix round 2: done — commits 8b1fdea..98851f9 (maximum matching; old confirmSummary removed; ticked DUPLICATE records as before) — desktopTest (--rerun-tasks) → tests=467 failed=0; speccheck 0/0/0. Scoped re-review running. Task 18 (Trash) started with a fresh implementer.
- 2026-11-25 Task 17 round-2 re-review: maximum matching, confirmSummary, ticked duplicates fixed. New Medium: free-first can trade an exact pair for one with a difference (P 42.30/10 Mar, Q 42.50/11 Mar; rows A -42.30/10, B -42.30/12, C -42.50/13 → A-P, B-Q, C unnamed). Fix queued after Task 18 (one writer at a time): take options in R118's order, keeping each only if a maximum matching is still possible.
- 2026-11-25 Task 18: built — commits d5ff9ee..d28a1c9, rules R121-R126 (R41, R42, R99, R112 changed) — tests=497 per implementer. Builder decisions: card/Loan categories move with recurring expenses on category delete; restoring a payment whose source changed follows R54; a restored Profile comes back without the receipt folder when another holds it. Task review running; Task 17 matching-order fix running in parallel (Pairing.kt only).
- 2026-11-25 Task 17 fix round 3: done — commits b12a6e9..f5f2dc9 (best maximum matching in R118's order) — implementer's proof tests=498 failed=0. Verified with the final proof.
- 2026-11-25 Task 18 review: matches the plan; round trips hold; no Critical/High. Medium: a receipt payment restored after its bank row was recorded alone double-counts (fix: notice + restore-as-pair choice). Lows: settled-source warning, spendingComposition default, inUse conservative (kept, documented), 5 test gaps. Fix round started.
- 2026-11-25 Task 18 fix round: done — commits bec44e7..1738687 (restore a receipt payment as its bank row's pair; settled-source notice; trashed required; inUse documented; 7 tests) — implementer's proof tests=505. Whole-branch review started.
- 2026-11-25 PR 4 proof before review: full proof (--rerun-tasks) → BUILD SUCCESSFUL, tests=505 failed=0; speccheck 0/0/0; --base origin/main ASKs R32, R33, R36, R107 (owner wording to confirm). Whole-branch review: no Critical/High; M1 twin rows dropped after pair-then-confirm, M2 bank payment restored beside its receipt double counts, M3 pair restore undoes re-filing; L1-L4. Fix round started.
- 2026-11-25 PR 4 whole-branch fixes: done — commits 8b0d260..1ad62a5 (R127 restore as a pair from either side; twin rows by count; difference part only by pairing; no throws) — full proof (--rerun-tasks) → BUILD SUCCESSFUL, tests=514 failed=0; speccheck 0/0/0; --base ASKs R23, R32, R33, R36, R107. Scoped re-review running.
- 2026-11-25 Scoped re-review of PR 4 fixes: all fixed; 3 Lows left open in the PR body (deleted twin can't be restored; paired receipt restore asks its difference category again; pairedSince cost). PR 4 opened: https://github.com/haziaferi/Tesoriere/pull/4 (head 1ad62a5).
PR 4: owner confirmed R23, R32, R33 as written (2026-11-26); R36 (payee less its changing words, as R120) and R107/R118 (a PAIR row can be turned down) reworded in ec3035c, awaiting the owner's OK.
- 2026-11-26 PR 4 pre-merge gap check: fresh review, then 3 fix rounds each re-reviewed (81721b7..f372178). Owner ruled: Unpair (R128), a pair keeps the bank payment's source when the store keeps none (R35, R119), twin rows told apart (R26). My proof: 549 tests, 0 failed, speccheck 0/0/0. Pushed f372178; PR body updated. Wording of R26, R35, R36, R107, R119, R122, R128 awaits the owner.
- 2026-11-26 Owner confirmed R26, R35, R36, R107, R119, R122, R128 on the condition of no contradiction and real-world fit; the check fixed R35 (kept source that does not exist, 16315d9) and unpair with a deleted line category (b5e7256). My proof: 550 tests, 0 failed, speccheck 0/0/0. Pushed b5e7256.
- 2026-11-26 Final gap check: fixes c6dded8..b0a8ba5 (R127 row kept once, restore pairs only a payment recorded since, pairing replacement category, unpair keeps hand-moved parts per owner). Proof 556 tests, 0 failed; CI green. PR 4 squash-merged as ffeedf4. Next: PR 5 (Tasks 19-24).
- 2026-11-26 PR 4b (phase1/merge-and-codes): R129 merge of a purchase recorded twice, R40 clause; PR 3 engine returns codes on refused input; review + 3 fix rounds (open-review twin counting, month marks, problem codes). Proof 582 tests, 0 failed. PR https://github.com/haziaferi/Tesoriere/pull/5 opened; R40/R129 wording awaits the owner.
PR 5: owner confirmed R40/R129 wording 2026-11-26 (no contradiction found); not merged yet.
PR 5: merged 2026-11-26 as 8e1ed7d (squash, 582 tests, CI 7/7). Next: PR 6 (Tasks 19-24).
- 2026-11-26 PR 6 (plan's PR 5, Tasks 19-24) started: branch phase1/storage-and-backup from 8e1ed7d in the money-core worktree; brief _review-2026-11-24/brief-pr6.md. Owner answer: a backup carries the Trash, restore replaces the device's Trash with the file's. Task 19: started.
- 2026-11-26 Task 19: built - commits c390795 (R130-R133, new section 18 Backup), fdcd129 - tests=606 per implementer. Builder: the file also carries AppState.profilesEnabled and receiptProfileId (fix round). Review started.
- 2026-11-26 Task 19 review: matches the plan; H1 (valid export with a trashed Profile's earlier items refused), M1 (trashed Profile id clashes), M2 (R23 check narrower, payloads unchecked), M3 (R130 folder wording), L1-L3; L4 left for Task 21. Builder: carry receiptProfileId, derive profilesEnabled on restore. Fix round 1 started.
- 2026-11-26 Task 19 fix round 1: done - 9f3d100, bf55ff4 - tests=617; scoped re-review: all fixed, 3 Lows (R131 wording being narrowed; encrypted mark as object reads plain, harmless; R130 Since builder). For Task 21: delete a restored Profile's Trash item in the same transaction as the restore, or the next export is refused.
- 2026-11-26 Task 19: done - commits c390795..34d7f75 - ./gradlew :shared:desktopTest --offline --rerun-tasks -> BUILD SUCCESSFUL, tests=617 failed=0; speccheck 0/0/0. Task 20: started.
- 2026-11-26 Task 20: built - c017236 (R134-R138), e2ebb8b - tests=638 per implementer. For the owner at PR time: Accounts switched on when an imported Profile has one; month mark from the oldest category reset. Review started.
- 2026-11-26 Task 20 review: change before merge. H1 card fixed-payment sweeps double-counted; M2 no-settings Profile reads empty; M3 Starting balance rows become payments; M4 twin keys; L5-L8. Owner answer: a card's payment is a transfer; a card with no charges logged in the file gets a category asked in the import review and counts as charges-not-logged (R109). Fix round 1 started.
- 2026-11-26 Task 20 fix round 1: done - 8a0cb6e..5a803cf (R139 added, owner; R134-R138, R51 changed) - tests=646. Re-review: all fixed; new M1 (card with charges from some month only loses earlier payoffs) and L2, L5 fixed in round 2 (started); L3 re-linked fixed payments, L4 hand-logged twin left as known limits.
- 2026-11-26 Task 20: done - commits c017236..34b1faf (R134-R139; R51 changed) - ./gradlew :shared:desktopTest --offline --rerun-tasks -> BUILD SUCCESSFUL, tests=649 failed=0; speccheck 0/0/0. Lows left: a payoff on the first charge's own day is a transfer; an unused payoff category kept on a charges-logged card. Task 21: started.
- 2026-11-26 Task 21: built - 7319532, e44bcf0 (R140-R143, R112 changed), 10cbf4b - full proof tests=671 per implementer; tests not seen failing first. Review started.
- 2026-11-26 Task 21 review: approve after changes. H1 unreadable values deleted by the next save; M2 stale save revives a deleted Profile; M3 REPLACE id clash; M4 restore atomicity test vacuous; L5, L6. Builder: pair restore outside the receipt Profile allowed; no destructive fallback. Fix round 1 started.
- 2026-11-26 Task 21 fix round 1: done - ea4c483, cb302cc - tests=683 (8 seen failing first). Re-review: H1 M3 M4 L5 L6 fixed; new High: public stale save; export refused by tolerated damage (no backup ever). Round 2 started.
- 2026-11-26 Task 21 round 2: done - 89cda2e, a866040 - tests=688. Re-review: both Highs fixed; round 3 (repair a payment whose parts no longer add up instead of leaving it out; dao/ValidatedBackup internal; orphans counted; stray folder cleared) started.
- 2026-11-26 Task 21: done - commits 7319532..c4146c7 (R140-R143; R112, R116, R121, R130 changed) - full proof --rerun-tasks -> BUILD SUCCESSFUL, tests=691 failed=0; speccheck 0/0/0. Lows left: a repaired payment's lines keep their categories; a Trash payment that does not add up drops its whole item. Task 22: started.
- 2026-11-27 Task 22: built - 312b1d3 (R144, R145; R142 Not changed), 2bb28af - full proof tests=711 per implementer. Builder choices for the owner: no migration without a snapshot; quick check read-only; notice kept in a marker file. SPEC-history lines appended by heredoc. Review started.
- 2026-11-27 Task 22 review: approve after changes. M1 crash mid-move loses the log, copy unannounced; M2 second notice overwrites the first; M3 a healthy store moved on CANTOPEN/IOERR; M4 half-written snapshot trusted; L5 steps 2-3 open for writing; L6 move() deletes a destination it did not create; L7 apps could open Room unguarded; L8 untested branches. Choices 1-5 agreed. Notes: cardPayoff is now accountPayoff, nothing to do; @ColumnInfo defaults move to the first real migration (phase 2). Fix round 1 started.
- 2026-11-27 Task 22 fix round 1: done - ce18312 (R144, R145 changed; data/RawStore.kt added; a locked store gives BUSY and is not opened) - tests=725 per implementer (12 seen failing first). Re-review started.
- 2026-11-27 Task 22: done - commits 312b1d3..ce18312 (R144, R145; R142 Not changed) - full proof --rerun-tasks -> BUILD SUCCESSFUL, tests=725 failed=0; speccheck 0/0/0. Re-review: all fixed, 7 partly (source scan has no app sources to scan yet). Lows left: no busy_timeout in the desktop probe (BUSY at once; the app needs a retry); two desktop instances can split a store from its log (lock file around the guard); a lone -shm raises a notice; the scan test cannot fail until the apps have sources; FrameworkRawStore VACUUM INTO read-only unproven on a device. Builder choice for the owner: no migration without a snapshot. Task 23: started.
- 2026-11-27 Task 23: built - 19489c1 (R146, new section 20), 17e7bbf - tests=732 per implementer (LockTest seen failing to compile first). No Lock.jvm.kt (existing actuals reused); hintProblem returns PasswordProblem (HINT_IS_PASSWORD); ASCII digits only; gate and wrong-try counting stay in phase 2's app store. Owner questions: Sci-Fin's forgotten-PIN erase (not ported); a damaged lock row. Review started.
- 2026-11-27 Owner answers (Task 23): a forgotten PIN offers Sci-Fin's erase of everything on the device after a typed confirmation: every Profile, the app row, the lock, the Trash and the snapshot and damaged copies; only a backup brings the data back. A lock row that cannot be read opens the app, reports the damage with a code, and asks for a new PIN.
- 2026-11-27 Task 23 review: approve after changes. M1 R146 promises the gate, leaving and the wrong-try counter, none built (mark phase 2); L2 cost bounds and 31-byte hash untested in effect; L3 negative count gives free tries; L4 comment. Fix round 1 started, with the owner answers (erase; damaged row).
- 2026-11-27 Task 23 fix round 1: done - cae0955 (R146 changed, R147 added; LockState, Pin.readable/state/nextFailedCount; ProfileRepository.eraseStore; data/Erase.kt) - tests=737 per implementer (seen failing first). STORE_NOT_COMPACTED untested. Re-review started.
- 2026-11-27 Task 23 re-review: change before merge. Findings 1-4 fixed. New: H1 the erase follows a Windows junction and deletes outside files (reproduced); M2 a blocked wal_checkpoint is ignored; L3 R121/R144/R145 do not name R147; L4 a cancel after commit leaves files without a code; L5 a damaged in-range pinLength blocks a length-bound gate. Fix round 2 started.
- 2026-11-27 Task 23 fix round 2: done - 1bc2d58 (R121, R144-R147 changed) - tests=742 per implementer; the Windows junction test ran here (not skipped) and failed first. Re-review started.
- 2026-11-27 Task 23 re-review 2: approve; all five fixed, own junction reproduction re-run clean. Lows left: a read-only file under snapshots is left and named; a store under a OneDrive folder leaves snapshots named. Round 3: c75aba4 (R146, R147 Since back to owner), 14a3147 (erase tests cite R121, R144, R145). speccheck --base ce18312 keeps 7 BLOCKs (older test files citing R121/R144/R145 did not change; the added exception is tested in EraseTest): accepted as a false positive, for the PR body.
- 2026-11-27 Task 23: done - commits 19489c1..14a3147 (R146, R147; R121, R144, R145 changed) - full proof --rerun-tasks -> BUILD SUCCESSFUL, tests=742 skipped=0 failed=0; speccheck 0/0/0. Task 24: started.
- 2026-11-27 Task 24: built - 75ef3b0 (R148), eec6b15 - tests=760 per implementer (AutoCopyTest seen failing to compile first). Builder choices for the owner: device in the copy name; old copies pruned per device only (14 kept); an unknown `every` reads as WEEKLY; a lastCopy in the future or unreadable makes a copy due. Review started.
- 2026-11-27 Task 24 review: approve after changes; choices 1-4 agreed. M1 `contents` writes a plain copy when the sealed password cannot be unsealed; M2 withFolder re-enables copies weekly (Sci-Fin kept the frequency); L3 future-dated copies kept forever; L4 case-only device clash; L5 two device-name cleaners; L6 two refusals without a code; L7 test gaps. Fix round 1 started.
- 2026-11-27 Task 24 fix round 1: done - 1ad4542 (R148 changed) - tests=764 per implementer. d4dd7a1 replaces a test device name too close to a real name with "Zoë's phone"; the old name stays in eec6b15's diff on this unpushed branch: ask the owner before pushing whether to rewrite it out. Re-review started.
- 2026-11-27 Task 24 re-review: approve; all seven fixed. Lows left: with the lock off a password the schedule does not hold is ignored (phase 2 caller must save withPassword first); turnOn on a daily copy makes it weekly (call it only while off).
- 2026-11-27 Task 24: done - commits 75ef3b0..d4dd7a1 (R148) - full proof --rerun-tasks -> BUILD SUCCESSFUL, tests=764 skipped=0 failed=0; speccheck 0/0/0. Whole-branch review started.
- 2026-11-27 Whole-branch review: approve after changes. H1 an export silently drops records the store could not read (dao.load already left them out), and a restore then deletes them; M2 no public way in for AppLock, CopySchedule, TrashItem.warned; Lows L3-L12 (AppState KDoc; ID_IN_USE swallowed in Trash restore; no CopyError for a backup not made; notificationPermissionGranted travels in backups; public test hook and internals; no Android erase entry; restore after erase untested; eec6b15 subject; fixture names that may be real; backupFile holds the write lock). Branch fix round started (H1, M2, L3-L9, L11; L10 for the PR body; L12 left).
- 2026-11-27 Branch fix round 1: done - 6871ba0..0bef00b (R130, R136, R138, R141, R143, R148 changed) - tests=774 per implementer. Backup.apply refuses (UNREADABLE_ON_DEVICE) while the device holds unreadable records, until called with deleteUnreadable; Export.Ok.unreadable listed apart. speccheck --base d4dd7a1: 4 BLOCKs on R141 (older citing files), like Task 23's. Owner items: notifications false or null for a new Profile; unreadable Trash items not blocking a restore; BAR CENTRALE in five main-branch tests and R119. Re-review started.
- 2026-11-27 Branch re-review: approve; all fourteen fixed, own --rerun-tasks run tests=774. N1 a Profile new to the device should read null (not asked), not false, Trash-held ones included (settles the first owner item); N2 deleteUnreadable not tied to the list the user saw; app_state absent gives Empty. Round 2 started (N1, N2, app_state).
- 2026-11-27 Branch fix round 2: done - 5b59434, 20db75a, 3d7a2ab - tests=776 per implementer. Scoped re-review and final proof started.
- 2026-11-27 Branch re-review 2: approve. Final proof (--rerun-tasks) -> BUILD SUCCESSFUL, tests=776 skipped=0 failed=0; speccheck 0/0/0; --base origin/main 0 ASK, 5 BLOCK on R51 (older citing files; tested in SciFinImportTest), noted in the PR body. PR body drafted in _review-2026-11-24/pr6-body.md. Waiting for the owner's go-ahead to push.
- 2026-11-27 Owner: squash before pushing (the old test device name stays out of GitHub); unreadable Trash items do not stop a restore; "Bar Centrale" stays; builder choices confirmed on the condition of no contradiction and real-world fit (none found; phase 2 must show SNAPSHOT_FAILED as free space plus retry, and add an install id to copy names). Squashed to cc146a2 (tree identical to 3d7a2ab, kept locally as phase1/storage-and-backup-full, unpushed); pushed; PR https://github.com/haziaferi/Tesoriere/pull/6 opened. Merge waits for the owner.
- 2026-11-27 Gap hunt before merge (owner asked; CI 7/7 green; tests=776 --rerun-tasks). Must fix: Android's AndroidSQLiteDriver installs the framework's default error handler, which deletes the store on corruption found at runtime; a Trash item with one payment whose parts don't add up is refused whole, so a deleted Profile cannot come back after a restore. Should fix: deleteProfile drops unreadable records silently; the lock turning on pauses plain copies with no notice; contents writes plain when a password is passed but none sealed; copies with unreadable records, and NOT_MADE has no producer; a stored non-finite Double makes backupFile throw; R133 hint/day on bad iterations or nonce (code shows both); untested R139 and R135 rows; PR body claims (first folder turns on weekly; only the guard opens the store; Trash orphans listed) and the squash body not naming the require/check calls; dead StoredKind GOAL/CATEGORY, untested kinds; untested deleteForever and Android wrappers. Phase 2 / later: the remaining Lows, a stale snapshot reused after a failed migration, older-schema backup reader, R01 vs R18 wording, "Esselunga" (real chain) in tests already on main. Waiting for the owner.
- 2026-11-27 Owner: fix all listed before merging. Gap-fix round started (M1, M2, S1-S8, and Esselunga renamed as S9; R01 wording and phase-2 Lows left).
- 2026-11-27 M1 blocked offline: sqlite-bundled-android 2.7.0 not cached. Owner: download it (one online Gradle run); Android uses BundledSQLiteDriver, the guard's probe moves to jvmCommon on the bundled library. APK before: 8,841,110 bytes.
- 2026-11-27 Gap-fix round: done - b2b989b..7c534c3 (R36, R80, R86, R120, R130, R133, R140, R141, R143, R144, R148 changed) - tests=790 per implementer; only sqlite-bundled-android 2.7.0 fetched online. APK 8.84 -> 13.78 MB (libsqliteJni.so for 4 ABIs). S4: no copy while records are unreadable (RECORDS_UNREADABLE). speccheck --base cc146a2: 14 BLOCKs (older citing files), 2 ASKs (R36, R120: store rename). Owner items: R36/R120 wording, APK size, S4. Re-review started.
- 2026-11-27 Gap-fix re-review: approve; tests=790 (--rerun-tasks). The framework VACUUM INTO device item can go (bundled on both); keep a device check that the native library loads and the guard runs. Owner: S4 writes the copy, owes RECORDS_UNREADABLE, prunes nothing while records are unreadable; APK +4.9 MB accepted (app bundle in phase 2); R36/R120 Granvolta wording confirmed. Last round started: S4 per answer, notice after FOLDER_UNREACHABLE, loanMath non-finite rate gives a code, dropped 0.00 Trash payment keeps its receipt recorded, R144 runtime SQLiteException noted.
- 2026-11-27 Last round: done - 9247db7..a5767db (R86, R130, R144, R148; R36, R120 confirmed) - tests=794 per implementer. A guard run in the same process after a runtime throw gave NOT_MOVED on Windows: phase 2 restarts the process. Re-review and final proof started.
- 2026-11-28 Re-review: approve; follow-up: leftOut > 0 also lacking; stale takes the CopyText; R148 states growth; R144 the NOT_MOVED line. Done in 99cbad4, becbbab - tests=795 per implementer; diff read by me. Final proof started.
- 2026-11-28 Final proof --rerun-tasks -> BUILD SUCCESSFUL, tests=795 skipped=0 failed=0; speccheck 0/0/0; --base origin/main 7 BLOCK (R51, R86 older citing files) and 2 ASK (R36, R120, confirmed). Pushed cc146a2..becbbab to PR 6, description rewritten. Merge waits for the owner.
- 2026-11-28 Owner: merge. PR 6 squash-merged as bc0d49e (CI 7/7 green). Tasks 19-24 done. Next: Task 25.
- 2026-11-28 Task 25: CodeQL default setup is configured for ["actions","python"] only, no "java-kotlin"; analyses on PR 5, PR 6 and main are actions and python only. Told the owner (their setting). R44 phase 1 gate: main bc0d49e green (tests, publish-check, Push on main); tests.yml runs the full proof command, which holds the first five R43 levels; the device walk is per release. Gate holds but for Kotlin in CodeQL.
- 2026-11-28 Owner: advanced setup, as in Price-compare. PR 7 https://github.com/haziaferi/Tesoriere/pull/7 (aee099c, .github/workflows/codeql.yml: java-kotlin manual Gradle build, actions, python; empty-database check). Build command passes locally. Waiting: the owner turns off the default setup; merge on the owner's go-ahead.
- 2026-11-28 Default setup off (not-configured). PR 7 checks 8/8 green: Analyze (java-kotlin) uploaded /language:java-kotlin on refs/pull/7/merge, 47 Kotlin source files in the database, 0 results; actions and python 0 results. The github-advanced-security bot's comment is informational, nothing to fix. Phase 1 gate holds once PR 7 merges.
- 2026-11-29 PR 7 gap check: the extraction step checked commonMain only; the app modules were not compiled. Fixed in 05d7b53 (each source folder's files must all be in the database; androidApp and desktopApp compiled, NO-SOURCE today). Tested locally: build BUILD SUCCESSFUL; the check passes on a full listing and fails without jvmCommon. Pushed; CI running.
- 2026-11-29 PR 7 CI 8/8 green on 05d7b53; the extraction step found every file (commonMain 47, jvmCommon 8, androidMain 1, desktopMain 1, apps 0). Owner: merge. Squash-merged as b4be8db. Task 25 done: phase 1's gate holds (R44); the device walk belongs to the first release.
- 2026-11-29 Owner added required status checks to the "main" ruleset: Analyze (java-kotlin), jvm, scan (GitHub Actions; branches need not be up to date). Confirmed through the API.
- 2026-11-29 PR 8 https://github.com/haziaferi/Tesoriere/pull/8: README "How changes land" names scan, jvm and Analyze (java-kotlin) and the CodeQL alert rule. Merge on the owner's go-ahead.
- 2026-11-29 PR 8 gap check: the alert rule was stated too narrowly and codeql.yml was not named; fixed in 3490caf. CI 8/8 green. Owner: merge. Squash-merged as 237f1b0.
- 2026-12-01 Tidying: the eight merged branches (PRs 1-8) were deleted on GitHub and locally, as was the local backup of PR 6's full history. This plan was added to the repository in PR 9, with its steps ticked and one log line reworded so it no longer quotes the old test device name. Phase 1 is closed; phase 2 starts with the design interview (R16).
