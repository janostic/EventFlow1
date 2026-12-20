# EventFlow — Architecture (Stage 1)

Status: **IMPLEMENTED for Phase 1.** Sections marked *(planned)* describe Phase 2–3 decisions that still need your approval.

Business-rule numbers (BR-xx) in this document and in code comments follow the master prompt (BR-01 to BR-25). Section 6 maps them to the proposal's BR-01 to BR-10.

---

## 1. Decisions made in this stage

| # | Decision | Reason | Changeable? |
|---|---|---|---|
| D1 | Application ID `com.eventflow.app` | Replaces the throwaway `com.jan.app`; nothing is registered in Firebase yet | Free to change **until** Phase 2 registration |
| D2 | One Activity per screen; data passed as the event ID in Intent extras | The proposal allows Intents or Navigation; Intents are the simplest to explain at the defense | Phase 3 may add a bottom-navigation host per role |
| D3 | XML layouts + ViewBinding + Material 3 Components | Required by the proposal and the master prompt | — |
| D4 | MVVM: Activity → ViewModel (StateFlow) → Repository interface → data source | Screens never touch data sources; Phase 2 swaps only the repository implementation | — |
| D5 | Registration rules live in one pure Kotlin object, `RegistrationEngine` | The same rules run in the Phase 1 lock and later inside a Firestore transaction, and they are unit-testable | — |
| D6 | Versions: AGP 8.5.2, Gradle 8.7, Kotlin 1.9.24, compile/target SDK 34, min SDK 26 | Opens in Android Studio Koala (2024.1.1) or newer; a safer choice for an unknown lab setup | Raise once the lab version is known |
| D7 | Timezone: store `Instant` (UTC), show and enter in **Asia/Manila** | BR-25; Firestore `Timestamp` maps to `Instant` | — |
| D8 | Waitlist = registration documents with status `WAITLISTED` plus `queueSequence`; **no separate waitlist collection** | One source of truth (see the audit, C-4) | *(needs approval: differs from the master prompt's `waitlist` subcollection)* |
| D9 | Seat counters (`occupiedCount`, `waitlistCount`, `waitlistSequence`) stored on the event and changed only by `RegistrationEngine` | The event list shows seats without reading every registration (proposal FR-05) | — |

## 2. Layers

```
┌───────────────────────────── Presentation ──────────────────────────────┐
│ Activities + XML layouts (ViewBinding)  ── RecyclerView adapters        │
│        │ observe StateFlow (repeatOnLifecycle)   ▲ user actions         │
│        ▼                                         │                      │
│ ViewModels (UiState data classes, one-shot events via Channel)          │
└────────────────────────────────┬────────────────────────────────────────┘
                                 │ interfaces only
┌──────────────────────────── Domain ─────────────────────────────────────┐
│ RegistrationEngine (register / joinWaitlist / cancel / eligibility)     │
│ EventValidator (form rules)                                             │
└────────────────────────────────┬────────────────────────────────────────┘
┌──────────────────────────── Data ───────────────────────────────────────┐
│ AuthRepository · EventRepository · RegistrationRepository (interfaces)  │
│ Phase 1: Local* implementations over an in-memory LocalDataStore + Mutex│
│ Phase 2+: Firestore implementations (Auth, transactions, Security Rules)│
└─────────────────────────────────────────────────────────────────────────┘
AppContainer creates the repositories once; ViewModel factories read it.
```

## 3. Package structure (actual)

```
com.eventflow.app
├── EventFlowApplication.kt, AppContainer.kt
├── data/model/            User, Event, Registration (+ status enums)
├── data/repository/       AuthRepository, EventRepository, RegistrationRepository
├── data/local/            LocalDataStore, SampleData, Local*Repository   (Phase 1 only)
├── domain/registration/   RegistrationEngine
├── domain/validation/     EventValidator
├── navigation/            AppNavigator (every Intent in one place)
├── utils/                 DateTimeUtils, ValidationUtils
└── ui/
    ├── common/            status chips, date-time picker, error messages, session guard
    ├── auth/              LoginActivity + ViewModel
    ├── events/            EventList, EventDetails (+ ViewModels, EventAdapter)
    └── organizer/         Dashboard, EventForm, ParticipantList (+ ViewModels, adapters)
```

ViewModels sit next to their screens rather than in one `viewmodel/` folder, so each feature folder is self-contained. The master prompt allows this ("logical organization guide").

## 4. Screen flow (Phase 1)

```
                         ┌──────────────┐
                         │ 1. Login     │  mock role: Participant | Organizer
                         └──────┬───────┘
              Participant ┌─────┴──────┐ Organizer
                          ▼            ▼
              ┌────────────────┐   ┌────────────────────────┐
              │ 2. Event List  │   │ 4. Organizer Dashboard │──(+ New event)──┐
              │ search+filters │   └───┬────────────────┬───┘                 │
              └──────┬─────────┘       │ Edit           │ Participants        ▼
                     │ tap card        ▼                ▼            ┌──────────────────┐
                     ▼         ┌──────────────────┐ ┌───────────────┐│ 5. Create / Edit │
          ┌─────────────────┐  │ 5. Create / Edit │ │ 6. Participant││    Event         │
          │ 3. Event Details│  │    Event         │ │    List       │└──────────────────┘
          └─────────────────┘  └──────────────────┘ └───────────────┘
   Logout (toolbar) on screens 2 and 4 → Login.

Event Details decision points:
  open + before deadline + not started + seats left ─► [Register]       → REGISTERED
  open + before deadline + full                     ─► [Join waitlist]  → WAITLISTED (#n)
  already registered, before cutoff                 ─► [Cancel registration] → CANCELLED, waitlist #1 promoted
  already registered, after cutoff                  ─► button disabled + reason
  waitlisted                                        ─► [Leave waitlist]
  closed / deadline passed / started / not participant ─► button disabled + reason
```

## 5. Data models and Firestore schema

Phase 1 models are the final Firestore shapes. `Instant` becomes `Timestamp`.

| Collection *(planned paths)* | Fields | Notes |
|---|---|---|
| `users/{uid}` | uid, fullName, email, contactNumber, role, isActive, createdAt, updatedAt* | Document ID = Firebase Auth UID |
| `events/{eventId}` | eventId, title, description, venue, startAt, endAt, capacity, **occupiedCount, waitlistCount, waitlistSequence**, registrationDeadline, cancellationCutoff, status, organizerId, createdAt, updatedAt, publishedAt, cancelledAt | Counters changed only together with a registration change |
| `events/{eventId}/registrations/{registrationId}` | registrationId, eventId, userId, participantName, status, queueSequence, registeredAt, promotedAt, cancelledAt, attendedAt, markedBy, qrTokenHash* | **Planned ID scheme:** `{uid}_{n}` or a deterministic `{uid}` "active slot" document so a transaction can detect duplicates without a query |
| `events/{eventId}/attendance/{attendanceId}` * | attendanceId, registrationId, userId, markedBy, method, checkedInAt | Phase 3 |
| `notifications/{notificationId}` * | notificationId, userId, eventId, type, title, message, isRead, createdAt | Phase 3 |
| `auditLogs/{logId}` * | logId, actorId, action, targetType, targetId, eventId, createdAt, metadata | Phase 3 |

\* not used in Phase 1.

`participantName` is copied into each registration on purpose, so the organizer's list needs one query instead of one read per participant.

## 6. Business rule matrix

| Master BR | Rule | Proposal BR | Phase 1 enforcement | Test |
|---|---|---|---|---|
| BR-01 | Only authenticated, active users use protected features | — | `requireSession()` guard on every screen; `ACCOUNT_INACTIVE` check in engine | engine test |
| BR-02 | New users get PARTICIPANT | FR-01 | *(Phase 2: Auth sign-up)*. Phase 1 uses a mock role | — |
| BR-03 | Only authorized users manage events | BR-09 | Organizer guard; ownership checks in dashboard, form, participant list and repository | repo test |
| BR-04 | Only OPEN events accept registrations | BR-03 | `checkEligibility` | engine test |
| BR-05 | No duplicate active registration | BR-02 | `checkEligibility` | engine test |
| BR-06 | Never exceed capacity | BR-01 | Engine capacity check inside `Mutex` | 25-thread race test |
| BR-07 | No registration after deadline | BR-03 | `checkEligibility` | engine test |
| BR-08 | No cancellation after cutoff | BR-05 | `cancel` | engine test |
| BR-09 | Cancellation releases one seat | BR-08 | `cancel` | engine + repo test |
| BR-10 | Earliest waitlisted gets the seat | BR-08 | `cancel` → lowest `queueSequence` | engine + repo test |
| BR-11–13 | Attended occupies; cancelled/waitlisted do not | BR-01 | `RegistrationStatus.occupiesSeat` | engine test |
| BR-14–17 | QR passes, check-in rules | BR-06 | *(Phase 3)* | — |
| BR-18 | Admin role management | FR-13 | *(Phase 3)* | — |
| BR-19 | Deactivated accounts cannot register | — | `ACCOUNT_INACTIVE` | engine test |
| BR-20 | Cancelled events refuse registration | BR-03 | `EVENT_CANCELLED` | engine test |
| BR-21 | Capacity ≥ occupancy | BR-07 | Validator **and** re-check under lock in repository | validator + repo test |
| BR-22 | History preserved | BR-04 | Cancellation changes status; nothing is deleted | engine test |
| BR-23 | Auditable status changes | BR-06 | Timestamps on every transition. *(audit log: Phase 3)* | — |
| BR-24 | Occupancy consistent | BR-01 | Counters and registrations saved together under one lock | repo test, sample-data test |
| BR-25 | Timezone policy | — | `DateTimeUtils.ZONE` = Asia/Manila | — |
| — | Status transitions limited | BR-04 | Engine only creates REGISTERED/WAITLISTED and moves active → CANCELLED or WAITLISTED → REGISTERED | engine test |
| — | Event form validation | BR-07, BR-10 | `EventValidator` | 10 validator tests |

## 7. Role permission matrix

| Capability | Participant | Organizer | Admin |
|---|---|---|---|
| Browse published events, search, filter | ✅ | — *(Phase 3: optional)* | ✅ *(Phase 3)* |
| Register / join waitlist / cancel own | ✅ | ❌ (`ROLE_NOT_ALLOWED`) | ❌ |
| Create, edit, publish own events | ❌ | ✅ | *(Phase 3)* |
| View participants of own events | ❌ | ✅ | ✅ all *(Phase 3)* |
| Mark attendance (manual / QR) | ❌ | ✅ own events *(Phase 3)* | ✅ *(Phase 3)* |
| Assign roles, activate/deactivate | ❌ | ❌ | ✅ *(Phase 3)* |

In Phase 1 these are enforced by screen guards and repository checks only. From Phase 2 on, Firestore Security Rules enforce them on the server. Hiding a button is never treated as security.

## 8. Firebase architecture *(planned, needs your decision)*

| Option | Plan | Server logic | Cost |
|---|---|---|---|
| **A (recommended)** | Spark (free) | Client Firestore transactions guarded by Security Rules that verify each counter change matches the registration write (`getAfter`) | Free |
| B | Blaze | Cloud Functions (callable) run the same `RegistrationEngine` logic server-side | Card required; usually inside the free allowance |

Either way the Android code calls the same repository interfaces. Only the implementation behind `RegistrationRepository` differs.

## 9. Milestones

| Milestone | Content | Status |
|---|---|---|
| Stage 1 | This document | IMPLEMENTED |
| Phase 1 / Checkpoint 1 | 6 screens, local data, rules, unit tests | IMPLEMENTED, **not BUILD VERIFIED** (no Android SDK on the development Mac) |
| Phase 2 / Checkpoint 2 | Firebase Auth + Firestore create/read | NOT STARTED, blocked on the Firebase project and the plan decision |
| Phase 3 / Checkpoint 3 | Full modules, QR, notifications, reports, rules | NOT STARTED |
| Phase 4 / Final | Tests, docs, APK, defense | NOT STARTED |
