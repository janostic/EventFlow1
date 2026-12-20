# EventFlow — Stage 0 Project Audit

Audit date: 2026-12-17. This file was re-created on the same day: the workspace had been emptied between sessions, including the first version of this audit.

## Findings at audit time

| Item | Finding |
|---|---|
| Android project | A small Compose demo app ("Jan", `com.jan.app`). Not EventFlow; incompatible with the XML/ViewBinding requirement. When Stage 2 started, the folder was found already emptied apart from leftover Gradle files |
| Firebase | None configured |
| Git | Not a repository; no remote; no git `user.name`/`user.email` on this Mac |
| Governing documents | Both found in `~/Downloads` and read in full: `MARIKIT_INTPROG Final Project - Proposal.pdf` (15 pp) and `02 INTPROG Final Project - Guidelines.docx.pdf` (4 pp). The proposal's instructor approval box is blank |
| Build tools on this Mac | **No JDK, no Android Studio, no Android SDK.** Node 24 and git are present. Builds cannot be verified here |

## Conflicts identified (decisions in [ARCHITECTURE.md](ARCHITECTURE.md))

- **C-1** Compose vs XML: rebuilt with XML + ViewBinding (done).
- **C-2** Application ID: `com.eventflow.app` (done; changeable until Firebase registration).
- **C-3** Cloud Functions need the paid **Blaze** plan; the proposal uses client transactions on the free plan. Recommended Option A (Spark + strict rules). **Awaiting your decision.**
- **C-4** Waitlist stored twice (status + subcollection). Recommended a single registration document with `queueSequence`. **Awaiting approval.**
- **C-5** Phase 1 screen list: the master prompt's 6 screens are used.
- **C-6** Proposal items kept: organizer "remove participant", My Registrations tabs, mock role at login (done).
- **C-7** Timing: per-event cancellation cutoff (default 24 h before start); attendance window 1 h before start to end; Asia/Manila timezone.
- **C-8** Lab Android Studio version unknown, so conservative versions were chosen (AGP 8.5.2 / Kotlin 1.9.24).
- **C-9** Checkpoints are only valid when verified in the lab; work stops at each checkpoint.

## Information still needed

1. Android Studio version on the lab computer.
2. Firebase plan decision (Spark or Blaze), ideally confirmed with the instructor.
3. Firebase project created by you; you place `google-services.json` in `app/` yourself.
4. GitHub repository URL and whether it is public or private.
5. Git name and email for commits.
6. Permission to install JDK 17 + Android SDK command-line tools on this Mac (to run builds and tests here).
