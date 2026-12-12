# Tapas: Design System ("Mala")

Chosen 2026-12-12 from three directions (Agni/ember, **Mala/indigo beads**, Ochre/robe).
Explorations: https://claude.ai/artifact/XVqwVLXnHxko17hRT2qcwK

## Concept

Practice is counted on a **mala**, a string of beads moved one by one. Progress is
**indigo dye**: cloth deepens a shade with every dip in the vat, as a habit deepens
with every day kept. The interface is quiet and cool, close to a prayer book page:
one sheet of paper, hairline rules and plenty of air. **Turmeric** appears only where
something is special: the guru bead, rest days and a running timer.

The one memorable element is **the bead**. It's the heatmap cell, the progress strand,
the check control and the legend. Everything around it stays disciplined and plain.

## Colour

Code: `ui/theme/Color.kt`. Tapas-only tokens via `TapasTheme.colors`.

| Role | Light | Dark | Use |
|---|---|---|---|
| Ground | `#EDEFF3` | `#0F1426` | Screen background, nav bar |
| Sheet | `#FFFFFF` | `#171D33` | The grouped habit list ("page") |
| Ink | `#1C2541` | `#E6E9F2` | Primary text, ink pill buttons |
| Muted | `#55607A` | `#A3ABC2` | Secondary text (≥ 5.6:1 on ground) |
| Hairline | `#E3E6EE` | `#262E4A` | Row dividers only |
| Primary (indigo) | `#1C2A5C` | `#C3D0F5` | Kept beads, checks, progress arcs |
| Turmeric | `#E0A21B` | `#F0B83A` | Guru bead, running timer. Never text on ground |
| Turmeric deep | `#A86F00` | (`#F0B83A`) | Rest rings in light mode, deep enough for 3:1 as a graphic |
| Madder | `#A8322D` | `#F2A69F` | Errors and destructive actions only |

**Heat ramp** (levels 0 to 4, SPEC §2.4 buckets: none, ≤25%, ≤50%, <100%, 100%):

| | 0 | 1 | 2 | 3 | 4 |
|---|---|---|---|---|---|
| Light | `#DDE1EA` | `#A9B4CF` | `#6F80AD` | `#3D4F85` | `#1C2A5C` |
| Dark | `#232B47` | `#34426E` | `#5165A0` | `#7E93CF` | `#C3D0F5` |

In dark mode the ramp runs toward light, so "more kept" always means more contrast with the ground.
Every level is a distinct **lightness** step, so the ramp reads in greyscale. Levels 2 to 4
meet 3:1 against the ground. Level 1 is a deliberately soft "something happened" tone: its exact
value is always available from the tooltip, TalkBack and the month calendar.

**No dynamic colour.** The palette is the identity, and fixed values keep heat levels honest.

## Typography

Code: `ui/theme/Type.kt`. Both fonts are bundled (OFL, licences in `assets/licenses/`), with no downloadable fonts.

- **Gotu** (Ek Type): a Devanagari-rooted display face, one weight. Used for the weekday header,
  screen titles, big numbers and the `तपस्` mark. Never below 22sp.
- **Hanken Grotesk** (variable): everything else, at 400, 500, 600 and 700.
- Scale: display 52/44/34, headline 30/26/22 (Gotu), title 20/17/15 semibold,
  body 16/15/13, label 14/13/12. Sentence case everywhere. No all-caps labels.
- Counters and timers use tabular figures (`TextStyle.tabular`) so digits don't jitter.

## Shape and spacing

- Sheets: 28dp corners. Pills (stepper, ink buttons, nav indicator): fully round. Beads: circles.
- No per-habit cards and no drop shadows. One sheet per section, with rows separated by
  hairlines inset 78dp so they start after the bead.
- 4dp spacing grid. Screen gutter 12dp for sheets, 24dp for text.
- Touch targets ≥ 48dp, and every control is at least that, beads included.

## The bead vocabulary (`BeadLook`)

| Look | Drawing | Meaning |
|---|---|---|
| `Level(0..4)` | Solid, heat ramp | A scored day's completion |
| `Dyed(f)` | Track bead filled bottom-up to `f` | Partial progress today (mala strand) |
| `Rest` | Turmeric ring | Planned rest. Distinct by **shape**, not only colour |
| `Future` | Dashed outline | A day still to come |
| `Blank` | Nothing | Before a habit existed (never shown as "missed") |
| today | Extra ink ring around the bead | Marks today in any grid |

## Components (`ui/components/`)

Each has light, dark and 200%-font previews (`@ThemePreviews`).

| Component | Notes |
|---|---|
| `BeadHeatmap` | Week columns × 7 days. Fit-to-width (compact strip) or fixed bead size with horizontal scroll that opens at the newest week (year view). Drawn on one canvas per week. TalkBack reads one summary per week. |
| `HeatLegend` | Less to More ramp plus the rest mark. Wraps on narrow screens. |
| `MalaStrand` | Today's habits as beads on a thread ending in the turmeric guru bead. Beads dye up with a soft spring. Shrinks to fit 1–15+ habits. |
| `CompletionBead` | Yes/no control. The ring fills with indigo and the check draws itself. Checkbox role, with haptic on toggle. |
| `ProgressBead` | Count and duration leading bead. The ring fills clockwise toward the target with the value inside. It turns turmeric while a timer runs and goes solid at 100%. |
| `Stepper` | − / + pill for counts, each half 48dp with its own label. |
| `InkPillButton` | Ink-filled pill for timer Start/Pause, exposing a state description. |
| `HabitSheet`, `HabitRow`, `HabitDivider` | The prayer-book list. Tapping the row text opens details, and the controls act independently. |
| `DayHeader`, `TapasMark` | Gotu weekday header, and the `तपस्` wordmark. |
| `TapasNavigationBar` | Today / History / Insights on the ground colour, with a mist-indigo pill indicator. |
| `TapasIcons` | A dozen 24dp line icons with 2dp round strokes, drawn in code (no icon library). |

## Motion

- **One signature moment:** completing a habit. The bead fills with a medium-bouncy spring,
  then the check draws in after 90ms, with a haptic tick. The matching mala bead dyes up on
  a slower, low-bounce spring, so the eye travels from the row to the strand.
- Counters and progress arcs animate with low-stiffness springs. Nothing animates on its own
  except a running timer.
- Compose animations follow the system *Remove animations* setting (durations scale to 0).

## Accessibility rules

- Text ≥ 4.5:1 (muted text is 5.6:1 or better). Turmeric is never used for text on the ground.
- Heat levels differ in lightness, and rest is a ring shape rather than a hue.
- TalkBack: beads are checkboxes with the habit name, steppers say "Add a glass" and
  "Remove a glass", the strand reads "Today: 2 of 4 habits kept, 1 in progress", and heatmap
  weeks read "Week of 4 August: 5 of 7 days fully kept, average 72 percent, 0 rest days".
- Layouts are checked at 200% font scale.
- `ContrastTest` enforces these ratios for every text pair and every information-carrying graphic in both themes, so a palette edit that breaks them fails the build.

## Do and don't

- **Do** let beads carry state. **Don't** add coloured pills, badges or emoji for status.
- **Do** keep one sheet per section. **Don't** wrap each habit in its own shadowed card.
- **Do** use turmeric for at most one thing per screen region. **Don't** use it decoratively.
- **Do** write plain sentence-case copy ("5 of 8 glasses"). **Don't** add motivational filler.
