# CommunityCare 🏡

A modern, accessible, and resilient community governance and issue tracking Android application designed for residential societies and apartment communities. Built strictly with modern Android native APIs and **zero third-party dependencies**.

---

## 📋 Table of Contents
1. [Overview & Purpose](#overview--purpose)
2. [Syllabus & Core Architecture Mapping](#syllabus--core-architecture-mapping)
3. [App Roles & Permissions Model](#app-roles--permissions-model)
4. [Screens & User Journeys](#screens--user-journeys)
5. [In-Memory Repository & Seed Data](#in-memory-repository--seed-data)
6. [Design System & Material 3 Theme](#design-system--material-3-theme)
7. [Unit Testing Suite](#unit-testing-suite)
8. [Setup & Running Instructions](#setup--running-instructions)

---

## 🎯 Overview & Purpose

**CommunityCare** addresses key municipal and facility maintenance challenges in residential societies:
- **Residents (Members)** report maintenance defects (water leaks, electrical faults, paving damage, security blindspots) by snapping a real-time photo, classifying category/priority, and tracking resolution.
- **Community Head** reviews pending tickets, assigns dedicated workers with phone numbers and target completion dates, and confirms resolution after on-site inspection.
- **Broadcasting & Civic Engagement**: Pinned critical alerts on the Home screen, schedule-backed community meetings with attendance tracking ("I will attend"), and constructive topic discussion threads.

---

## 📚 Syllabus & Core Architecture Mapping

This project was built strictly using modern native Android and Kotlin standard library tools without external dependencies (no Room, no Firebase, no Retrofit, no Hilt, and **no Coil**):

| Syllabus Unit / Concept | Implementation in CommunityCare | File Reference |
| :--- | :--- | :--- |
| **Kotlin Language Features** | • **Data classes**: `Ticket`, `User`, `Meeting`, `CommunityAlert`, `Household`<br>• **Enum classes**: `TicketStatus`, `TicketCategory`, `TicketPriority`, `AlertSeverity`, `UserRole`<br>• **Sealed class**: `AppResult<T>` (`Success`, `Error`)<br>• **Scope functions**: `apply`, `let`, `also`, `run`<br>• **Extension functions**: `Long.toFormattedDate()`, `Long.toFormattedDateTime()`, `Long.toRelativeTime()`<br>• **Collections**: `filter`, `map`, `groupBy`, `sortedByDescending`, `take` | [`model/Models.kt`](app/src/main/kotlin/com/example/communitycare/model/Models.kt) |
| **Jetpack Compose & Material 3** | • **Material 3 Custom Theme**: Calm Teal primary, Warm Amber for Pending, Blue for Will Be Done, Green for Verified, Red for Critical.<br>• **Shapes**: 16dp rounded corners for cards (`Shape.kt`).<br>• **Typography**: Consistent scale across headers, labels, and body text.<br>• **Dark/Light Support**: Dynamic system theme switching supported. | [`ui/theme/Color.kt`](app/src/main/kotlin/com/example/communitycare/ui/theme/Color.kt)<br>[`ui/theme/Theme.kt`](app/src/main/kotlin/com/example/communitycare/ui/theme/Theme.kt)<br>[`ui/theme/Shape.kt`](app/src/main/kotlin/com/example/communitycare/ui/theme/Shape.kt) |
| **Reusable Components** | • `TicketCard`, `StatusChip`, `SeverityChip`, `PriorityChip`<br>• `SectionHeader`, `EmptyState`, `AppTextField` (animated error messages)<br>• `PrimaryButton` (min 48dp touch target, progress state)<br>• `AlertCard`, `MeetingCard` | [`ui/components/CommonComponents.kt`](app/src/main/kotlin/com/example/communitycare/ui/components/CommonComponents.kt) |
| **Image Loading (No Coil)** | Uses `ImageDecoder` (API 28+) and `BitmapFactory` fallback via `ContentResolver` on `Dispatchers.IO` to decode `ImageBitmap` safely without external libraries. | [`ui/components/UriImage.kt`](app/src/main/kotlin/com/example/communitycare/ui/components/UriImage.kt) |
| **Navigation Compose** | Single `NavHost`, `rememberNavController()`, 5-destination bottom `NavigationBar` with back-stack preservation (`popUpTo`, `saveState`, `restoreState`), argument passing (`ticketDetail/{id}`). | [`navigation/AppNavigation.kt`](app/src/main/kotlin/com/example/communitycare/navigation/AppNavigation.kt) |
| **Intents (Explicit & Implicit)** | • **Explicit Intent**: Launches dedicated `TicketDetailActivity` passing `EXTRA_TICKET_ID`.<br>• **Implicit Dial Intent**: `Intent.ACTION_DIAL` with `tel:workerPhone`.<br>• **Implicit Share Intent**: `Intent.ACTION_SEND` for sharing tickets & society join codes. | [`navigation/AppNavigation.kt`](app/src/main/kotlin/com/example/communitycare/navigation/AppNavigation.kt)<br>[`TicketDetailActivity.kt`](app/src/main/kotlin/com/example/communitycare/TicketDetailActivity.kt) |
| **Activity Lifecycle & Logging** | Overrides and logs `onCreate`, `onStart`, `onResume`, `onPause`, `onStop`, `onDestroy` in both `MainActivity` and `TicketDetailActivity` using consistent `TAG = "CommunityCareLifecycle"`. | [`MainActivity.kt`](app/src/main/kotlin/com/example/communitycare/MainActivity.kt)<br>[`TicketDetailActivity.kt`](app/src/main/kotlin/com/example/communitycare/TicketDetailActivity.kt) |
| **Runtime Permissions** | `CAMERA` and `POST_NOTIFICATIONS` declared in `AndroidManifest.xml`. Requested via `ActivityResultContracts.RequestPermission()` with rationale dialog and "Open Settings" fallback. | [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml)<br>[`MainActivity.kt`](app/src/main/kotlin/com/example/communitycare/MainActivity.kt)<br>[`ui/screens/TicketScreens.kt`](app/src/main/kotlin/com/example/communitycare/ui/screens/TicketScreens.kt) |
| **State Management** | State hoisting with Compose `mutableStateListOf` and `mutableStateOf` in singleton `CommunityCareRepository` for instant reactive updates. Form state preserved across configuration changes using `rememberSaveable`. | [`data/CommunityCareRepository.kt`](app/src/main/kotlin/com/example/communitycare/data/CommunityCareRepository.kt) |
| **Business Rules & Validation** | • Household capacity cap of 6 members enforced in Repository & UI.<br>• Role security: Only Head can assign workers and mark verified.<br>• Linear status progression: `PENDING` ➔ `WILL_BE_DONE` ➔ `VERIFIED`.<br>• Duplicate ticket prevention within 1 minute.<br>• Worker phone 10-digit validation & future date verification.<br>• Double-tap submission blocking. | [`data/CommunityCareRepository.kt`](app/src/main/kotlin/com/example/communitycare/data/CommunityCareRepository.kt) |
| **Unit Testing** | 15 JUnit tests verifying role restrictions, household capacity caps, status transitions, validations, and filtering. | [`data/CommunityCareRepositoryTest.kt`](app/src/test/kotlin/com/example/communitycare/data/CommunityCareRepositoryTest.kt) |

---

## 👥 App Roles & Authentication System

### Seed Demo Accounts & Credentials
The app features real authentication with separate login credentials for testing both user perspectives:

| Role | Name | Email | Password | Permissions |
| :--- | :--- | :--- | :--- | :--- |
| **Community Head** 👑 | Sarah Jenkins | `sarah.head@greenfield.org` | `head123` | Create community, verify tickets, assign workers, post alerts, schedule meetings |
| **Resident Member** 👤 | Rahul Sharma | `rahul.member@greenfield.org` | `member123` | Report issue tickets with photo, comment, join discussions, view alerts, toggle attendance |

- **1-Tap Quick Sign-In**:
  - The `LoginScreen` features dedicated 1-tap quick demo sign-in cards for both the Head and Member accounts, allowing frictionless switching on a single test device without manual typing.
- **Account Registration (`RegisterScreen`)**:
  - Full Name (min 3 chars), Email, Phone (validated exactly 10 digits), Password (min 6 chars).
  - Interactive role picker (Head vs Member).
  - Household assignment enforcing the strict 6-member capacity cap.
- **Session & Role Switcher**:
  - The `ProfileScreen` displays active credentials, role badge, community code sharing, and a `"Log Out / Switch Account"` button navigating back to `LoginScreen`.
  - A `"Switch role (demo)"` toggle is also preserved for rapid in-app role testing.

---

## 💾 Storage Architecture & Data Persistence

1. **Captured Photo Storage**:
   - Photos taken via the implicit camera intent (`TakePicturePreview`) are compressed as JPEG (`Bitmap.CompressFormat.JPEG, 90`) and written directly to the app's sandboxed private internal storage:
     `context.filesDir/photos/ticket_<timestamp>.jpg`
   - File references are stored as local `file://` Uris in the `Ticket` model.
   - **Zero Coil**: Decoded efficiently using `BitmapFactory.decodeFile` and `ImageDecoder` on `Dispatchers.IO` in custom composable [`UriImage.kt`](app/src/main/kotlin/com/example/communitycare/ui/components/UriImage.kt), with automatic fallback and error placeholders.
2. **Entity State & Reactivity**:
   - In accordance with the prompt's strict zero-external-library constraint (no Room, no Firebase, no Retrofit), all tickets, users, alerts, meetings, topics, and households are managed in an in-memory repository [`CommunityCareRepository.kt`](app/src/main/kotlin/com/example/communitycare/data/CommunityCareRepository.kt).
   - Backed by Compose's reactive `mutableStateListOf` and `mutableStateOf`, guaranteeing instantaneous UI recomposition when status changes or new issues are reported.

---

## 🧪 Unit Testing Suite

All business logic, role restrictions, capacity limits, authentication, and status rules are verified by **22 passing JUnit tests** in [`app/src/test/kotlin/com/example/communitycare/data/CommunityCareRepositoryTest.kt`](app/src/test/kotlin/com/example/communitycare/data/CommunityCareRepositoryTest.kt):

1. `testHouseholdLimit_rejectsJoiningWhenFull`: Enforces max capacity 6; rejects 7th member.
2. `testHouseholdLimit_allowsJoiningWhenUnderCapacity`: Allows joining when slots are available.
3. `testRoleRestrictions_memberCannotAssignWorker`: Prevents regular members from assigning workers.
4. `testRoleRestrictions_memberCannotVerifyTicket`: Prevents regular members from marking tickets verified.
5. `testValidStatusTransitions_pendingToWillBeDoneToVerified`: Validates forward lifecycle transitions.
6. `testInvalidStatusTransitions_pendingCannotSkipDirectlyToVerified`: Rejects jumping directly from Pending to Verified.
7. `testInvalidStatusTransitions_verifiedCannotMoveOrRevert`: Rejects invalid transitions once verified.
8. `testDuplicateTicketPrevention_rejectsIdenticalTitleWithinOneMinute`: Prevents duplicate submissions within 60s.
9. `testValidationFunctions_titleAndDescriptionConstraints`: Validates minimum length requirements.
10. `testValidationFunctions_phoneMustBeTenDigits`: Validates 10-digit phone requirement.
11. `testValidationFunctions_targetDateInPastRejected`: Rejects target dates in the past.
12. `testTicketFilteringByStatus`: Validates counts across Pending, Will Be Done, and Verified.
13. `testTicketFilteringByCategoryAndSearch`: Tests keyword search and category filtering.
14. `testMeetingAttendanceToggle`: Tests attendance increment/decrement toggle.
15. `testDiscussionTopicAndCommentValidation`: Validates non-empty comment submission.
16. `testLogin_withValidHeadCredentials_succeedsAndSetsHeadUser`: Tests Head login flow.
17. `testLogin_withValidMemberCredentials_succeedsAndSetsMemberUser`: Tests Member login flow.
18. `testLogin_withWrongPassword_fails`: Verifies rejection of incorrect passwords.
19. `testLogin_withNonExistentEmail_fails`: Verifies error on unknown email addresses.
20. `testRegister_withValidInput_createsUserAndLogsIn`: Verifies new resident account registration.
21. `testRegister_withDuplicateEmail_fails`: Enforces uniqueness on registered email addresses.
22. `testRegister_validatesEmailAndPhoneAndShortPassword`: Verifies all input format constraints.

Run unit tests via command line:
```bash
./gradlew testDebugUnitTest
```

---

## 🚀 Setup & Running Instructions

### Prerequisites
- JDK 17, 21, or 25
- Android SDK Platform 34+ (compileSdk 37)
- Android Virtual Device (AVD) e.g., Pixel 7 Pro or physical Android device

### Build Debug APK
```bash
./gradlew assembleDebug
```
The APK is generated at: `app/build/outputs/apk/debug/app-debug.apk`.

### Run Unit Tests
```bash
./gradlew testDebugUnitTest
```

### Install and Launch App on Connected Emulator/Device
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.example.communitycare/.MainActivity
```
