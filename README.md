# EventFlow — Community Event Registration System

A native Android app (Kotlin, XML layouts) that lets community members find and register for local events, and lets organizers manage events, capacity, waitlists and participant lists.

INTPROG Final Project · Case Study 30 — Community Event Registration.

> **Current stage: Phase 1, local prototype.** It runs without Firebase, using clearly marked sample data that resets when the app restarts. Firebase Authentication and Cloud Firestore arrive in Phase 2. See [docs/DEVELOPMENT_PHASES.md](docs/DEVELOPMENT_PHASES.md).

## Features in Phase 1

- **Login with a mock role** (Participant or Organizer), with email and password format validation.
- **Participant:** a list of upcoming published events with search (title or venue) and filters (seats available, next 7 days). Event details show slots left. Participants can register, join the waitlist when an event is full, cancel before the cutoff, and leave the waitlist.
- **Organizer:** a dashboard of their own events with live totals. They can create and edit events, using date and time pickers and full validation, save drafts or publish. They can see each event's participant list with status filters and search.
- **Rules enforced:** capacity is never exceeded, even under simultaneous registrations. Duplicate registrations are prevented. Registration deadline, cancellation cutoff, first-come-first-served waitlist promotion, and capacity no lower than seats taken are all enforced.

## Technology

| | |
|---|---|
| Language | Kotlin 1.9.24 |
| UI | XML layouts, ViewBinding, Material Components 1.12 (Material 3 theme, light and dark) |
| Lists | RecyclerView with `ListAdapter` + `DiffUtil` |
| Architecture | MVVM: Activity → ViewModel (StateFlow) → Repository interface |
| Async | Kotlin Coroutines |
| Build | Gradle 8.7 (wrapper included), Android Gradle Plugin 8.5.2, Kotlin DSL, version catalog |
| SDK | min 26 (Android 8.0), target/compile 34 |
| Backend (Phase 2+) | Firebase Authentication, Cloud Firestore |

Architecture, screen flow, data design and the business-rule matrix: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Requirements

- **Android Studio Koala (2024.1.1) or newer.** It includes the JDK 17 that the build needs.
- Android SDK Platform 34 (Android Studio offers to install it).
- An emulator or phone running Android 8.0 or newer.

## Get the code and open it

```bash
git clone <repository-url>
cd EventFlow
```

1. In Android Studio: **File → Open**, then select the project folder (the one containing `settings.gradle.kts`).
2. Wait for **Gradle sync** to finish. The first sync downloads Gradle 8.7 and the libraries, so an internet connection is needed.
3. Choose a device and press **Run ▶**.

No Firebase configuration is needed for Phase 1.

## Sample accounts (Phase 1)

Any password of 6 or more characters works. There is no real authentication yet.

| Role | Email | Notes |
|---|---|---|
| Participant | `juan@eventflow.local` | Registered for two events |
| Organizer | `organizer@eventflow.local` | Owns all five sample events |
| Participant | `ana.reyes@eventflow.local` | Registered for First Aid Seminar (use her to trigger waitlist promotion) |

Any other email creates a new local account with the role you select.

### What the sample events demonstrate

| Event | Demonstrates |
|---|---|
| Barangay Livelihood Fair | Normal registration (12 / 30 taken) |
| First Aid Seminar | Full event (5 / 5) with 2 people on the waitlist |
| Community Clean-up Drive | Registration open but the **cancellation cutoff has passed** |
| Youth Leadership Workshop | **Registration deadline has passed** |
| Health Awareness Seminar | **Draft**: visible to the organizer only |

## Build and test from the command line

```bash
./gradlew assembleDebug     # APK in app/build/outputs/apk/debug/
./gradlew test              # JVM unit tests (validator, registration engine, repositories)
```

On Windows use `gradlew.bat`. These commands need a JDK 17 on the PATH, or they can be run from Android Studio's terminal.

## Project layout

```
app/src/main/java/com/eventflow/app/
  data/model/        User, Event, Registration
  data/repository/   repository interfaces
  data/local/        Phase 1 in-memory data + sample data
  domain/            RegistrationEngine (business rules), EventValidator
  navigation/        AppNavigator (all screen-to-screen Intents)
  ui/                auth, events (participant), organizer, common components
app/src/test/        unit tests
docs/                audit, architecture, test cases, phase tracker
```

## Known limitations (Phase 1)

- Data is kept in memory and resets when the app process ends.
- Login does not check passwords; roles are chosen on the login screen.
- No admin screens, QR codes, notifications or reports yet (Phase 3).
- The code has **not yet been compiled or run**: it was written on a machine without the Android SDK. Run it in Android Studio and record the results in [docs/TEST_CASES.md](docs/TEST_CASES.md).

## Troubleshooting

| Problem | Fix |
|---|---|
| "Android Gradle plugin requires Java 17" | Android Studio → Settings → Build Tools → Gradle → Gradle JDK = *jbr-17* (or newer) |
| "This version of the Android Gradle plugin is not supported" | Android Studio is older than Koala; update it, or tell the developer the lab version so the plugin version can be lowered |
| "Failed to find target android-34" | Tools → SDK Manager → install Android 14 (API 34) |
| Sync cannot download | Check the internet connection or proxy; the first sync must download Gradle and the libraries |
