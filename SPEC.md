# Tapas — Product & Technical Spec

> *Tapas (तपस्)*: Sanskrit for disciplined effort, the heat of steady practice.
> A fully offline daily tracker for habits, counts and time.

Status: **Approved v1**. All five phases built on branch `alpha`. Last updated 2026-12-12.

---

## 1. Principles

1. **Offline and private by construction.** No login, backend, analytics or ads, and no `INTERNET` permission (stripped from the merged manifest and verified at build time). Data leaves the phone only when you export a file yourself.
2. **Honest record.** Strict streaks, a limited edit window and planned rest days. The app supports discipline and doesn't let you game it.
3. **One-tap daily use.** Logging today takes one tap (yes/no), one tap per increment (counts) or one tap to start (timers).
4. **Calm, warm and distinctive.** A meditative look with Tapas's own palette, not a stock Material template. The visual direction is settled in Step 3 and recorded in `DESIGN.md`.

---

## 2. Features

### 2.1 Habits
| Aspect | v1 behaviour |
|---|---|
| **Goal types** | **Yes/No**: done or not. **Number target**: reach N units, e.g. 8 glasses or 20 pages, with a custom unit label. **Duration**: reach N minutes, logged with the built-in timer or entered by hand. |
| **Frequency** | **Every day**, **specific weekdays** (e.g. Mon/Wed/Fri) or **N times per week** (flexible days). |
| **Identity** | Name and optional short description ("why"). Icon and colour keys are stored in the schema, but v1 doesn't show them: in the Mala design, beads carry state, so per-habit colours would compete. |
| **Organisation** | Drag-to-reorder. **Archive** hides a habit and keeps its history, which stays visible in the overall heatmap. Delete is permanent and asks for confirmation. |
| **Schedule changes** | Changing the frequency or target applies **from today forward**. Past days are judged by the schedule that was active then (see `habit_schedule` in §4). |

### 2.2 Logging & editing
- Today screen: tap to toggle Yes/No, **+ / −** steppers for counts (long-press opens exact entry), and a **start/stop timer** or manual minutes entry for durations.
- **Edit window: today plus the previous 7 days.** Older days are read-only and show a lock hint.
- An optional one-line **note** per habit per day.
- Overshooting is allowed (12/8 glasses). Value is stored as-is, and progress is capped at 100% for scoring.

### 2.3 Streaks & rest days
- **Strict streaks.** A due day that isn't completed breaks the streak.
- **Today is pending.** An incomplete today never breaks a streak until the day is over.
- **Planned rest days.** You can mark a date range as rest (illness, travel), for **all habits or one habit**, but only for **today or future dates** so rest can't excuse a miss after the fact. Rest days neither break nor extend a streak.
- **Weekly habits (N/week)** keep streaks in **weeks**: a week counts if the target N was met. The current week is pending. Rest days inside a week lower that week's required N proportionally (rounded down, minimum 0).
- Per habit, the app shows the **current streak**, **best streak** and **completion %** (completed due days / due days, rest excluded).

### 2.4 Heatmaps
| View | Where | Cell value |
|---|---|---|
| **Compact strip** | Top of Today | Last ~12–16 weeks of the overall score |
| **Overall year** | History tab | Overall daily score (below) |
| **Per-habit year** | Habit detail | That habit's daily progress (0–100%, partial for number/duration) |
| **Month calendar** | History tab (toggle) and Habit detail | Same values, as a month grid with day numbers. Tapping an editable day opens its log sheet |

- **Overall daily score** = mean progress across habits **due** that day (rest excluded). For an N/week habit, a logged day counts as one completed due day, and an unlogged day is excluded so it neither helps nor hurts.
- Score maps to **5 intensity levels** (none, 1–25, 26–50, 51–99, 100%). A **distinct mark** shows rest days, and days before a habit existed are blank, never "missed".
- Cells are ≥ 12dp visually, and scrubbing or tapping a cell shows a date+value tooltip. Each week column carries a TalkBack summary (see §6).
- Week start (Mon/Sun) comes from settings.

### 2.5 Timers
- One running timer at a time. **Pausing saves**: the session's time is added to that day's entry immediately, and *Start* begins a new session. There's no half-saved paused state to lose. Starting another habit's timer pauses (and saves) the first and says so.
- The timer state is a **start timestamp** persisted in DataStore, not a counting loop, so it survives process death, reboot and leaving the app.
- An **ongoing notification** shows a live chronometer of the day's total, with a **Pause** action. When the target is reached it alerts once and keeps counting.
- A session is credited to the **date the timer started**. A session that crosses midnight stays with its start day. A forgotten timer logs at most **12 hours**.

### 2.6 Reminders & notifications
- **Per-habit reminders**: one or more times, fired only on due days and skipped if already complete. They carry a **"Done" action** (Yes/No) or **"+1"** (count).
- **Evening summary**: one notification at a time you choose, listing habits still open today. Skipped if everything is done.
- **Running-timer notification** (§2.5).
- Inexact alarms (`setAndAllowWhileIdle`) mean no exact-alarm permission is needed. Each reminder fires daily and decides at fire time whether to speak. Reminders are rescheduled on boot, time or timezone change and app update.
- Permissions: `POST_NOTIFICATIONS` (requested in context the first time you add a reminder) and `RECEIVE_BOOT_COMPLETED`.

### 2.7 Insights
- **Habit detail**: current/best streak, completion % (30 days, 1 year, all time), totals (units or minutes), year heatmap, month calendar and trend chart.
- **Weekly review**: completion per habit for the selected week, best and worst day, delta vs. the previous week, plus totals for count and duration habits. Swipe between weeks.
- **Monthly review**: the same per month, plus a **trend line** of the daily overall score.
- **Trend charts**: bar charts by week or month of units or minutes, and a line chart of the completion rate. Drawn with a custom Compose `Canvas` (no chart library) so they match the design.

### 2.8 Backup & settings
- **Export**: the system file picker (SAF `CreateDocument`) writes a single versioned **JSON** file (`tapas-backup-YYYY-MM-DD.json`) containing all habits, schedules, entries, rest periods, reminders and settings.
- **Import**: opening a file validates it fully (schema version, referential integrity) **before** touching data, shows a summary ("12 habits, 2,340 entries"), then **replaces** all data inside a single transaction after confirmation. Reminders are rescheduled.
- Android Auto Backup is **disabled** (`allowBackup=false` plus data extraction rules) so nothing syncs to any cloud implicitly.
- **Settings (DataStore)**, from a Settings screen added in phase 3: theme (system/light/dark), week start, evening summary on/off and time, haptics on/off, and a per-type notification overview.

---

## 3. Screens & navigation

A bottom navigation bar with **Today · History · Insights**, and Settings reached from the top-app-bar icon.

| Screen | Contents |
|---|---|
| **Today** | Date header (swipe or arrows move back through the 7-day edit window), compact heatmap strip, a "X of Y done" progress ring, a list of due habits (cards with inline controls), a collapsed "Not due today" section, and a FAB to add a habit. |
| **Habit editor** (full-screen sheet) | Name, icon, color, goal type with target and unit, frequency, reminders, description. A live preview card. |
| **Habit detail** | Header with streak flame-equivalent, stats row, per-habit year heatmap, month calendar, trend chart, and notes list. Menu: edit, rest days, archive, delete. |
| **Day log sheet** | A bottom sheet for any editable date. Shows all habits due that day with controls and notes. |
| **History** | Overall year heatmap (year switcher) ↔ month calendar toggle, plus a list of rest periods. |
| **Insights** | Segmented Week / Month with a review summary, per-habit bars and trend charts. |
| **Rest days** | Plan a rest range (all habits or one), and list or cancel upcoming ones. |
| **Settings** | Appearance, week start, notifications, backup & restore, manage archived habits, about/licences. |
| **Welcome** (first launch) | One screen: what Tapas is, strict streaks with rest, and privacy. The first habit is created from Today's empty state, and notification permission is asked in context when a feature first needs it. |

Every screen gets `@Preview`s for light and dark, at default and large font scale.

---

## 4. Data model

All dates are stored as **`LocalDate` epoch days (Int)**, which don't depend on timezone. A day is the **local calendar date at the moment of logging** (§5.3).

```text
habit
  id               Long PK
  name             String
  description      String?
  icon             String        // key into curated icon set
  color            String        // key into Tapas palette (not raw ARGB → theme-safe)
  goalType         YES_NO | COUNT | DURATION
  unit             String?       // "glasses", "pages" (COUNT only)
  sortOrder        Int
  createdOn        Int  (epochDay)
  archivedOn       Int? (epochDay)

habit_schedule                    // versioned: schedule/target history
  id               Long PK
  habitId          FK → habit (cascade)
  effectiveFrom    Int  (epochDay)   // unique (habitId, effectiveFrom)
  frequency        DAILY | WEEKDAYS | TIMES_PER_WEEK
  weekdayMask      Int               // bit 0 = Mon … bit 6 = Sun (WEEKDAYS)
  timesPerWeek     Int?              // 1..7 (TIMES_PER_WEEK)
  target           Int               // YES_NO: 1, COUNT: units, DURATION: seconds

entry
  habitId          FK → habit (cascade)
  date             Int  (epochDay)   // PK (habitId, date)
  value            Int               // YES_NO: 0/1, COUNT: units, DURATION: seconds
  note             String?
  updatedAt        Long (epoch millis, audit only)

rest_period
  id               Long PK
  habitId          FK? → habit (null = all habits)
  startDate        Int  (epochDay)
  endDate          Int  (epochDay, inclusive)
  reason           String?

reminder
  id               Long PK
  habitId          FK → habit (cascade)
  minuteOfDay      Int   // 0..1439, local wall-clock time
  enabled          Boolean
```

**DataStore (Preferences)**: `theme`, `weekStart`, `eveningSummaryEnabled`, `eveningSummaryMinute`, `haptics`, `onboardingDone`, and the `runningTimer` state (habitId, startedAtEpochMillis, startedOnEpochDay, accumulatedSeconds for pause).

Room uses **exported schemas** with migration tests from v1 onward.

---

## 5. Architecture

### 5.1 Stack
- **Kotlin**, **Jetpack Compose**, **Material 3**, single-activity, **edge-to-edge**.
- **Navigation 3** (type-safe back stack and adaptive scenes later).
- **Manual DI** (a small `AppContainer`; Hilt was dropped as unnecessary build risk on AGP 9). **Room** with KSP. **DataStore Preferences**. **kotlinx.serialization** for the backup JSON.
- **Coroutines + Flow** throughout, and **WorkManager** only where needed (none planned in v1; alarms use `AlarmManager`).
- Gradle Kotlin DSL with a version catalog and the latest stable AGP, Kotlin and Compose BOM at build time. `minSdk 31` (Android 12), `targetSdk` and `compileSdk` latest stable.
- **No network-capable dependencies.** The merged manifest is checked in CI/Gradle for `android.permission.INTERNET` (build fails if present).

### 5.2 Layers (MVVM, unidirectional data flow)
```
ui/        Screen composables ← UiState (immutable)    → UiEvent → ViewModel
           ViewModel: StateFlow<UiState>, combines repository Flows
domain/    Pure Kotlin, no Android: ScheduleResolver, StreakCalculator,
           ProgressScorer, HeatmapBuilder, ReviewCalculator, EditWindowPolicy
data/      Room DAOs + entities, DataStore, repositories, BackupSerializer
platform/  Notifications, AlarmScheduler, TimerController, BootReceiver
core/      Clock abstraction (TimeSource: now(), zone()), DayTicker
```
Single module with package boundaries in v1. All date math lives in `domain/` and takes an injected **`TimeSource`** so tests control "now" and the timezone.

### 5.3 Date & time rules (unit tested)
- "Today" = `LocalDate.now(timeSource.zone())`. A **`DayTicker`** Flow emits the current date and re-emits at local midnight and on `ACTION_DATE_CHANGED`, `ACTION_TIME_CHANGED` and `ACTION_TIMEZONE_CHANGED`, and when the app resumes. All screens derive from it, so the UI rolls over live at midnight.
- Entries are keyed by local date at the time of logging. **Travel doesn't rewrite history**: a day logged in Tokyo stays that date after flying to London.
- Timezone shifts can make "today" jump forward or back (e.g. westward travel replays a date). Streaks and the edit window always use the current local date, and a repeated date simply reuses its existing entry.
- DST: date math uses `LocalDate` only (never "now minus 24h"), so 23- or 25-hour days have no effect.
- Timers credit the **start date**. Reminder times are wall-clock local times, recomputed after a timezone change.

### 5.4 Testing strategy
- **Unit tests (JVM)** for all `domain/` logic, with a table of edge cases: midnight rollover, 23:59 → 00:00 logging, timezone change mid-streak (east and west), DST transitions, missed days, rest at start/middle/end of a streak, schedule change mid-streak, N/week across week boundaries and week-start setting, habit created mid-week, archived habits, overshoot, and the edit-window boundary (day 7 vs. day 8).
- **Room DAO tests** (in-memory, Robolectric), **migration tests**, and **backup round-trip tests** (export → import → identical).
- **ViewModel tests** with Turbine and a fake `TimeSource`.
- **Compose UI tests** for the critical flow: create a habit → log → streak shows.
- **Accessibility**: contrast checks on palette tokens (WCAG AA 4.5:1 text, 3:1 non-text including heatmap level steps), ≥ 48dp touch targets, `contentDescription`/semantics on every control and heatmap, tested with TalkBack and at 200% font scale.

---

## 6. Accessibility commitments
- Heatmap levels are distinguishable by **lightness step**, not hue alone. Rest days use a distinct glyph/pattern, not only color.
- TalkBack reads heatmap cells as e.g. *"Tuesday 3 March: 3 of 4 habits, 75%"* and weeks as grouped summaries so it isn't 365 swipes.
- All controls ≥ 48×48dp. Steppers and toggles expose state ("Water, 5 of 8 glasses").
- Motion respects the system *Remove animations* setting.

---

## 7. Phased plan

**Step 3 (before any code): design.** Present 2–3 visual directions. You pick one, and I record it in `DESIGN.md` and build the Compose theme plus the core components (habit card, heatmap, stepper, progress ring) with previews.

Each phase ends with a build that **compiles, passes tests and installs on your phone**, plus instructions for testing it. I then wait for you.

| Phase | Scope | You can test |
|---|---|---|
| **1. Foundation & Today** | Project scaffold, theme, Room (habit, schedule, entry), DataStore, `TimeSource`/`DayTicker`. Habit editor (all 3 goal types, all 3 frequencies, manual duration entry), Today screen with inline logging, 7-day back-navigation, reorder, archive/delete. Domain: schedule resolver, progress, **streaks**, edit window, with full unit tests. Manifest INTERNET guard. | Create habits, log today and past days, see streaks update, leave it running past midnight. |
| **2. Heatmaps & history** | Compact strip, overall year, per-habit year, month calendars, habit detail screen with stats, rest periods (plan/cancel, streak integration), day log sheet. Heatmap and rest-day unit tests. | Browse history, plan a rest day, check heatmap accuracy and TalkBack readout. |
| **3. Timers & notifications** | Timestamp-based timer with ongoing notification, per-habit reminders with Done/+1 actions, evening summary, boot/timezone rescheduling, permission flow. | Start a timer, lock the phone, finish from the notification. Receive reminders. |
| **4. Insights** | Weekly and monthly reviews, trend charts (custom Canvas), completion % periods. Review calculator tests. | Swipe through weeks and months and compare totals. |
| **5. Backup, settings & polish** | JSON export/import with validation, settings screen, onboarding, animation pass, full accessibility audit, R8 release build, app icon. | Export, wipe the app, import and everything returns. Install the release build. |

### Built after v1
- **Home screen widgets** (Glance): *Today* (4×3, resizable) with tick, +1 and timer Start/Pause, and a live system chronometer while a timer runs. *Heatmap* (4×2, resizable) fits as many recent weeks as the size allows, shows this week's share kept, and opens History. Both follow light and dark, redraw on any data change and roll over at midnight. Settings offers "Add to home screen". Ideas not built yet: a 2×2 mala ring and a single-habit widget.

### Later ideas (not in v1)
- Categories/areas and time-of-day sections
- Limit-type goals ("stay under N")
- Mood / daily journal
- Optional automatic local backup to a chosen folder
- "Day starts at" setting (e.g. 3 AM for night owls)
- Tablet/foldable adaptive layouts (two-pane via Navigation 3 scenes)
- Optional app lock, CSV export, Material You toggle
- Wear OS companion

---

## 8. Open questions
None blocking. Defaults chosen for you, which you can change:
1. **Week starts Monday** by default (setting available).
2. **Edit window = today plus 7 previous days.** Rest days can be planned for today or the future only.
3. **Timer sessions crossing midnight** credit the start date.
4. **Import replaces** all data, with no merge.

---

## 9. Version 2: share cards, Train and Abilities
Designed on the design canvas and approved on 13 December 2026. Built in this order, each phase tested on the emulator.

### 9.1 Share cards (phase A)
- Three cards, each a 1080 × 1920 image (Instagram story size), drawn on the phone with Android's Canvas:
  - **Streak:** the current run, "Every day since …" for day habits, and the last 15 weeks as beads with today ringed.
  - **Milestone:** a mala of 108 beads, one per day of the current run, with the guru bead. A run of exactly 108 days reads "A full mala of …". Milestones are 7, 21, 30, 50, 108 and 365 days, or 4, 12, 26 and 52 weeks.
  - **This week:** up to six habits with a bead for each day, and "N of M kept". Today counts once it's kept.
- Looks: Indigo, Paper and Night. Habit names can be hidden.
- Opened from the Share button on a habit's screen. The preview is the image that gets shared.
- Share to Instagram (shown only when it's installed), to any app through Android's share sheet, or save to Pictures/Tapas. The image goes through a read-only content URI from the app's cache; nothing is uploaded and no permission is needed.

### 9.2 Train (phase B)
Workout logging for calisthenics first: bodyweight, pull-up bar and dumbbells. Ideas come from openGym, reimplemented from scratch: its AGPL code and licensed exercise media aren't used.
- **Train tab** (fourth tab): the week as lettered beads (done, missed, today, planned, rest), the next routine with its day and Start workout, an empty workout, this month's workouts, working sets and reps, latest records, sets per muscle this week (aim 10 to 20) and four skill paths.
- **Library:** 67 built-in exercises with Tapas's own names and muscle lists, grouped pull-up bar, dumbbells, bodyweight, then barbell and machines. "Equipment I have" puts the person's kit first; other exercises stay listed under "Not in your kit". People can add their own.
- **Routines:** name, weekdays, and per exercise: sets, reps or seconds, load (bodyweight, added, assisted or weight), weight and rest. "Home calisthenics" sets up Push A, Pull A and Legs A in one tap.
- **Workout:** sets prefilled from last time, with "Last time" beside each. Double progression: when every planned set hit the target last time, weight goes up a step (1 kg a hand for dumbbells, 2.5 kg otherwise) or bodyweight work gains a rep. Optional RIR, warm-up sets, add or remove sets and exercises, a turmeric rest timer that buzzes when rest ends, a "New record" badge, and Finish (unticked sets are dropped; an empty session is discarded).
- **Exercise progress:** most reps (bodyweight), longest hold, or estimated one-rep max (Epley, up to 12 reps), with records and the last ten sessions.
- **Skill paths:** pull-up (dead hang to one-arm), push-up, squat and core. A path sits after the furthest step met.
- **Data:** Room schema v2 adds exercise, routine, routine_item, workout and workout_set tables via an automatic migration. Backups are schema 2 and include Train; schema 1 backups still restore.
- **Not built yet:** plate calculator, supersets and drop sets, body-weight log and chart, a rest-timer notification while the app is closed, and CSV import from Strong, Hevy and FitNotes.

### 9.3 Abilities (phase C)
- **Six abilities:** Strength, Endurance, Mobility, Focus, Vitality and Calm.
- **Tagging:** each habit's editor has a "Builds" row. Until the person picks, the tags follow a guess from the habit's name (Meditate builds Calm, Run builds Endurance, Read builds Focus, Water builds Vitality). A deliberately empty choice is kept as empty.
- **XP:** a kept day gives 10 XP, shared among the habit's abilities; a partly kept day gives its share. A running streak adds 1/60 per day of the run, up to half again at 30 days. Weekly habits earn without a streak bonus. Missed days, rest days and archived habits never take XP away. A finished workout gives Strength 1 XP per 100 kg moved plus 1 per 30 s held, at most 60 a day.
- **Levels:** level n needs 100 × n XP to reach n + 1; the overall level counts all XP at 300 × n. Progress shows as ten beads that dye in. A level reached today shows a banner.
- **Screens:** a "Level N" chip on Today opens Abilities (overall level, six abilities with their sources, recent gains). Each ability has a detail page with its rules and gains.
- **Body map:** front and back figures with each muscle shaded by working sets in the last 4 weeks (under 2.5 a week falling behind, 5 steady, 10 growing, 10 or more growing most), with labels pointing at each group. Art: react-native-body-highlighter, MIT, licence in `assets/maps`.
- **Mind map:** a side view of the brain with four areas shaded by recent XP: focus and calm (Focus, Calm), movement (Strength, Endurance), memory (Focus) and balance (Mobility). It says plainly that it's a picture of effort, not a brain scan. Art: Gray's Anatomy brain diagram, public domain.
- **Data:** Room schema v3 adds `habit_ability` by automatic migration (checked by upgrading a seeded v2 install). Backups are schema 3 and carry each habit's abilities; older files restore with the name-based guess.

### 9.4 Food
- **Food tab:** the day as a thali with four bowls (breakfast, lunch, snacks, dinner) that fill towards each meal's share of the plan (25, 35, 10 and 30%), then protein, carbs and fat, the next meal, the day's energy, and what was eaten. Links lead to water (the Water habit), weight, the week and the plan.
- **Foods:** `assets/food/foods.json` holds 1,226 Indian and everyday foods with household portions, and 40 meal ideas. `tools/food/build_foods.py` builds it: dishes are worked out from raw ingredients and cooked weight, using USDA SR Legacy (CC0). Home cooking varies, so the app calls them estimates. People add packaged foods from the label, recipes from ingredients, saved meals, or just calories. A logged entry keeps its own numbers, so changing a food never changes the past.
- **Plan:** resting energy (BMR, Mifflin-St Jeor) × everyday movement (1.2, 1.35, 1.5 or 1.7, workouts not included), plus average workout energy from the last 28 days of Train (today left out; at least 7 days), less or plus 7,700 kcal per kg of the chosen pace. Protein 1.6 g per kg, fat 25% of energy, the rest carbs.
- **Safety:** never under 1,500 (male formula) or 1,200 kcal (female formula) unless the body uses less than that; pace at most 0.6 kg and 1% of weight a week; no deficit under 18, when underweight (BMI under 18.5) or for an underweight goal. No streaks or XP for eating less, and over-plan is never red.
- **Day's energy:** BMR + everyday movement + workouts finished that day, against what was eaten, gives the deficit or surplus. A workout uses 4 METs above rest for its length, held between 1.5 and 4 minutes per finished set. Today's deficit is marked "so far"; a past day under 1,200 kcal with three or more meals logged gets a note that a bigger deficit isn't better.
- **Weight:** one weigh-in a day, shared with Train's bodyweight. The trend is an exponential average; pace is the slope of the last four weeks.
- **XP:** 5 Vitality for logging three meals and 5 for reaching 90% of protein.
- **Not possible offline:** barcode lookup, photo recognition, coaches, and steps or heart rate from a watch.
