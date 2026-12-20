# EventFlow — Development Phases and Checkpoints

Status words: NOT STARTED · IN PROGRESS · IMPLEMENTED · BUILD VERIFIED · FUNCTIONALLY TESTED · BLOCKED.
A checkpoint is **PASSED** only when the instructor validates it on the laboratory computer (guidelines §6).

## Phase 1 — Analysis, Design and Local Prototype

| Deliverable | Where | Status |
|---|---|---|
| Problem analysis, target users, functional requirements | Proposal §1–4 (approval box blank) | Written by student |
| Business rules and validation | [ARCHITECTURE.md §6](ARCHITECTURE.md) | IMPLEMENTED |
| Screen flow | [ARCHITECTURE.md §4](ARCHITECTURE.md) | IMPLEMENTED |
| Kotlin data models | `data/model/` | IMPLEMENTED |
| Proposed Firebase structure | [ARCHITECTURE.md §5](ARCHITECTURE.md) | IMPLEMENTED (design) |
| Android project (XML, ViewBinding, Material) | repository root | IMPLEMENTED, **not BUILD VERIFIED** |
| 6 screens with navigation and data passing | `ui/` | IMPLEMENTED, not run |
| RecyclerView with custom adapters | `EventAdapter`, `OrganizerEventAdapter`, `ParticipantAdapter` | IMPLEMENTED, not run |
| Local sample data (5 events) | `data/local/SampleData.kt` | IMPLEMENTED |
| Local registration validation | `RegistrationEngine`, `EventValidator` + 37 unit tests | IMPLEMENTED, tests NOT RUN |

**Checkpoint 1 (BUILD → RUN → NAVIGATE → DISPLAY LOCAL DATA): NOT YET CHECKED.**
To verify: open the project in Android Studio, run the unit tests, run the app, and execute P1-01 to P1-21 in [TEST_CASES.md](TEST_CASES.md). Then commit and tag `checkpoint-1`.

## Phase 2 — Firebase Foundation: NOT STARTED

Blocked on: the Firebase project (your account), the Spark/Blaze decision, and Checkpoint 1.
Plan: `FirebaseAuthRepository` (sign-up creates `users/{uid}` with PARTICIPANT and retries the profile write if it fails), `FirestoreEventRepository` (create and read `events`), `google-services.json` setup guide, first `firestore.rules`.

## Phase 3 — Complete Application: NOT STARTED
## Phase 4 — Testing, Refinement, Defense: NOT STARTED
