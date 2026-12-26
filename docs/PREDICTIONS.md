# App predictions and your rules (Slingshot 2.0.11)

This page explains what Slingshot's **Most used** and **Predicted** rows learn, how to see it,
and how your own rules take priority.

## Signals

Slingshot uses only apps opened from Slingshot (home screen, dock, folders, drawer):

1. **Usage only** — launch count and last launch time per app. Always on. Slingshot does not
   ask for or read Android Usage Access. The prediction data screen shows Android Usage Access
   as not granted and says Slingshot does not use it.
2. **Usage plus time** — the hour of day and day of week of each launch. Always on; uses the
   phone clock. Recent launches count more (score halves every 72 hours).
3. **Usage plus place** — the learned place of a launch: Home, Work or Other. Off by default.
   Needs **Use location for predictions** (App drawer settings) and the location permission.
   Turning location off removes saved coordinates. Home is the place with the most late-night
   launches; Work is another place with the most weekday 09:00–16:59 launches. Places are
   clusters within 150 m.
4. **Your rules** — enabled rules, in this order: Always show, time window (when day and hour
   match), place (when the current learned place matches). Learned apps fill the remaining
   places. A rule app is never replaced by a learned app in the same slot.

## Priority order

1. **Never suggest** always wins. The app never appears in Predicted or Most used, even if an
   Always show, place or time rule also exists for it.
2. **Always show** adds the app and beats place or time rules for the same app.
3. **Time window** and **Place** pin the app when the current day/time or learned place matches.
4. **Learned model** (usage, time, day, place) fills the rest.

When enabled rules disagree for one app, the rules screen shows a short warning. It never
hides one rule silently. Examples: Never suggest with Always show, Always show with a place or
time rule, or two time windows that overlap on a day.

## Rules and storage

Rules live in the launcher database table `prediction_rules` (schema 37): app key, rule type,
place, days, start and end minute, enabled flag. A `.slingshotbackup` file also holds a readable
`prediction_rules.json` entry. Restore checks that entry; older backups without it restore as
before and have no rules. **Learned data stays in a private preferences file on the phone and is
not in the backup.** The backup screen says this too.

## The prediction data screen

Open it from **Slingshot settings → App drawer → Prediction data** or the **Prediction data**
link on the Predicted row in the drawer. It shows:

- usage, time and place signals as on or off, with location permission, Android location
  setting and Android Usage Access state in plain words;
- launch count per app, biggest first, with last launch time, usual hours and days, and places
  where the app was opened;
- learned places, or why they are off;
- **Delete history** for one app, **Delete all learned data** (rules stay), and **Reset
  predictions to empty** (removes learned data and all app rules). Each asks for confirmation
  and says what it removes.

Never collected: no accounts, no contacts, no content. Nothing leaves the phone.

## Reasons on Predicted items

Each Predicted icon shows one short line under it, not over it: `Pinned: always`,
`Pinned: weekday mornings`, `Pinned: at home`, `You open this at 08:00`, or
`Based on your recent use`.
