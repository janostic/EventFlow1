# EventFlow — Functional Test Cases

Rule: a test is marked **PASS** only after it has actually been run. Nothing here has been executed yet. The development Mac has no Android SDK or JDK, so every Actual Result is blank and every status is **NOT RUN**.

Two kinds of tests:
- **Automated unit tests** (`app/src/test`): run with `./gradlew test` or *Run 'All Tests'* in Android Studio.
- **Manual checkpoint tests** (below): run on an emulator or phone, then fill in *Actual result* and *Status*.

Sample accounts (Phase 1, any password of 6+ characters):
- Participant: `juan@eventflow.local` (Juan Dela Cruz)
- Organizer: `organizer@eventflow.local` (Carlo Reyes)

---

## A. Phase 1 manual tests (Checkpoint 1)

| ID | Description | Preconditions | Steps | Test data | Expected result | Actual result | Status | Remarks |
|---|---|---|---|---|---|---|---|---|
| P1-01 | App launches | Fresh install | Run app | — | Login screen with EventFlow logo and prototype notice | | NOT RUN | |
| P1-02 | Login validation | Login screen | Tap **Sign in** with empty fields, then with `abc` / `123` | — | "Email is required"/"Password is required", then "Enter a valid email address"/"at least 6 characters"; no navigation | | NOT RUN | BR-10 (proposal) |
| P1-03 | Participant login | — | Email `juan@eventflow.local`, password `secret1`, role Participant, Sign in | — | Event List opens, subtitle "Signed in as Juan Dela Cruz" | | NOT RUN | |
| P1-04 | Role mismatch | — | `organizer@eventflow.local` with role Participant | — | Message: "This account is an Organizer account…" | | NOT RUN | |
| P1-05 | Event list shows published sample events only | P1-03 | Look at list | — | 4 events with SAMPLE badge; **Health Awareness Seminar (draft) not shown** | | NOT RUN | Drafts hidden |
| P1-06 | Search and filter | P1-03 | Type `parish`; clear; tap **Seats available**; tap **Next 7 days** | — | Search shows First Aid Seminar only. Seats available hides First Aid (full) and Youth (deadline passed). Next 7 days hides Livelihood Fair | | NOT RUN | RecyclerView filtering |
| P1-07 | Event details + data passing | P1-03 | Tap Barangay Livelihood Fair | — | Correct title, date, venue, deadline, cutoff, "Slots left 18 / 30"; "Your registration: Registered" | | NOT RUN | Event ID passed by Intent |
| P1-08 | Registration with seats | Log in as new participant `ana.test@mail.com` | Open Livelihood Fair, tap **Register** | — | "You are registered"; slots go 18 → 17; status card appears | | NOT RUN | BR-06 |
| P1-09 | Duplicate prevention | P1-08 | Reopen the same event | — | No Register button; only Cancel registration | | NOT RUN | BR-05 |
| P1-10 | Full event → waitlist | Participant logged in | Open First Aid Seminar (5/5), tap **Join waitlist** | — | "You joined the waitlist"; "You are #3 on the waitlist" | | NOT RUN | |
| P1-11 | Deadline passed | Participant | Open Youth Leadership Workshop | — | Register disabled; "The registration deadline has passed." | | NOT RUN | BR-07 |
| P1-12 | Cancel before cutoff | P1-08 | Tap **Cancel registration** → Yes, cancel | — | Seat released (17 → 18); Register shown again | | NOT RUN | BR-08, BR-09 |
| P1-13 | Cancel after cutoff | Juan logged in | Open Community Clean-up Drive | — | Cancel disabled; "The cancellation cutoff has passed…" | | NOT RUN | BR-08 |
| P1-14 | Organizer dashboard | Organizer logged in, fresh app start | Look at dashboard | — | 5 events incl. Draft; stats Events 5, Seats taken 32, Waitlisted 2 | | NOT RUN | 12+5+7+8 = 32 |
| P1-15 | Create event — validation | Organizer | New event → tap **Publish** with empty form; then capacity `0`; end before start | — | Each field shows its error; nothing is saved | | NOT RUN | |
| P1-16 | Create and publish event | Organizer | Fill all fields with valid values, Publish | Title "Test Fun Run", cap 3 | Toast "Event published"; appears on dashboard as Open; visible to participants | | NOT RUN | |
| P1-17 | Save draft | Organizer | New event, valid fields, **Save as draft** | — | Shown as Draft on dashboard; **not** in participant list | | NOT RUN | |
| P1-18 | Edit event, capacity rule | Organizer | Edit Livelihood Fair, set capacity 5 → Save changes | — | "Capacity cannot be lower than the seats already taken"; banner shows 12 seats taken | | NOT RUN | BR-21 |
| P1-19 | Participant list + filters | Organizer | Participants on First Aid Seminar; tap each status chip; search `Paolo` | — | 5 Registered, 2 Waitlisted (#1 Paolo Ramos, #2 Kristine Aquino); search finds Paolo | | NOT RUN | |
| P1-20 | Waitlist promotion end-to-end | P1-10 done as `juan@…` | Log in as `ana.reyes@eventflow.local` (registered in First Aid) → cancel → log in as organizer → First Aid participants | — | Ana cancelled; Paolo Ramos promoted to Registered; waitlist now Kristine #1, Juan #2; still 5/5 | | NOT RUN | BR-10 |
| P1-21 | Logout | Any user | Toolbar logout → confirm | — | Back at Login; Back button does not return to the previous screen | | NOT RUN | |

## B. Automated unit tests (written; not yet run)

| File | Covers |
|---|---|
| `domain/EventValidatorTest.kt` (10 tests) | Required fields, length, end after start, past dates, capacity integer/limit/occupancy, deadline and cutoff rules |
| `domain/RegistrationEngineTest.kt` (19 tests) | Register, duplicate, re-register after cancel, full, deadline, started, status, inactive/role, waitlist sequence, duplicate waitlist, position, cancel before/after cutoff, FIFO promotion, ownership, final states, leave waitlist, seat occupancy |
| `data/LocalRepositoryTest.kt` (5 tests) | **25 simultaneous registrations for 1 seat → exactly 1 succeeds**; cancellation and promotion saved together; client cannot set counters; capacity/ownership on edit |
| `data/SampleDataTest.kt` (3 tests) | Five sample events, all marked sample; counters match registrations; demo scenarios present |

Result: **NOT RUN.** Record the output of `./gradlew test` here after running it.

## C. Required master test list (TC-01 – TC-24)

| ID | Test | Phase | Status |
|---|---|---|---|
| TC-01 | Participant account registration | 2 | NOT STARTED |
| TC-02 | Valid login | 2 (Phase 1 mock: P1-03) | NOT RUN |
| TC-03 | Invalid login | 2 (Phase 1 mock: P1-02) | NOT RUN |
| TC-04 | User profile creation | 2 | NOT STARTED |
| TC-05 | Event creation | 1 → 2 | NOT RUN (P1-16) |
| TC-06 | Event editing | 1 → 2 | NOT RUN (P1-18) |
| TC-07 | Event publishing | 1 → 2 | NOT RUN (P1-16/17) |
| TC-08 | Event browsing | 1 → 2 | NOT RUN (P1-05/06) |
| TC-09 | Registration with available capacity | 1 → 3 | NOT RUN (P1-08) |
| TC-10 | Duplicate registration prevention | 1 → 3 | NOT RUN (P1-09) |
| TC-11 | Full capacity and waitlist | 1 → 3 | NOT RUN (P1-10) |
| TC-12 | Registration deadline validation | 1 → 3 | NOT RUN (P1-11) |
| TC-13 | Cancellation before cutoff | 1 → 3 | NOT RUN (P1-12) |
| TC-14 | Cancellation after cutoff | 1 → 3 | NOT RUN (P1-13) |
| TC-15 | Automatic waitlist promotion | 1 → 3 | NOT RUN (P1-20) |
| TC-16 | Simultaneous final-seat registration | 1 (unit) → 3 (Firestore) | NOT RUN (unit test written) |
| TC-17 | QR generation | 3 | NOT STARTED |
| TC-18 | QR attendance | 3 | NOT STARTED |
| TC-19 | Duplicate attendance prevention | 3 | NOT STARTED |
| TC-20 | Unauthorized role access | 2–3 (rules) | NOT STARTED |
| TC-21 | Organizer ownership validation | 1 → 3 | NOT RUN (unit test written) |
| TC-22 | Administrator role management | 3 | NOT STARTED |
| TC-23 | Event cancellation notification | 3 | NOT STARTED |
| TC-24 | Event report calculations | 3 | NOT STARTED |
