
# SAFEsaSTI

**A faster and simpler way to report campus emergencies, receive response updates, and signal for help.**

![Platform](https://img.shields.io/badge/Platform-Android-green)
![Language](https://img.shields.io/badge/Language-Java-orange)
![Backend](https://img.shields.io/badge/Backend-Firebase-yellow)
![Messaging](https://img.shields.io/badge/Messaging-Firebase%20Cloud%20Messaging-orange)
![Status](https://img.shields.io/badge/Status-Beta-blue)
![Version](https://img.shields.io/badge/Version-0.5.0--beta-blue)

## About the Project

SAFEsaSTI is an Android-based campus emergency reporting application designed for the students and faculty of STI College Ortigas-Cainta.

The application aims to simplify emergency reporting through an intuitive, gesture-based interface and voice recording system, reducing the need to type lengthy descriptions during critical situations.

SAFEsaSTI integrates Firebase Cloud Messaging (FCM), enabling authorized campus dispatchers to communicate directly with reporters, provide emergency response updates, and distribute campus-wide safety advisories through push notifications.

The system automatically sends report receipt, dispatch, and resolution notifications as incidents progress, supported by scheduled fallback processing, automatic retries, and duplicate notification prevention.

SAFEsaSTI also features an offline Rescue Beacon designed to help individuals signal their presence to nearby rescuers when conventional communication methods are unavailable.

The application incorporates an automated Reporter Conduct Management System (RCMS) designed to promote responsible emergency reporting, discourage system abuse, and preserve emergency response resources.

SAFEsaSTI is developed as an academic project with the goal of improving campus safety, emergency communication, and response coordination.

## Key Features

### Gesture-Based Emergency Reporting

Quickly select an emergency category by dragging the SOS button in the corresponding direction:

- 🟡 **Medical** — Swipe left.
- 🟢 **Fire & Rescue** — Swipe up.
- 🔵 **Security** — Swipe right.

### Rescue Beacon

An offline audible distress signaling feature designed for situations where individuals may be trapped, unable to communicate, or in need of nearby assistance.

- Hold the SOS button for three seconds to activate the Rescue Beacon.
- Hold the SOS button again for three seconds to deactivate it.
- Operates without an internet connection after initial account verification.
- High-intensity dual-tone distress audio designed for mobile speakers.
- Alternating five-second ringing and five-second silence intervals.
- Background audio playback, including when the device screen is locked.
- Inward gray wave animation during activation and deactivation gestures.
- Outward red wave animation during distress audio playback.
- Haptic feedback upon successful hold gesture completion.
- Notification-based deactivation when notification access is available.
- Automatic gesture cancellation when the user releases early or begins dragging.
- Automatic beacon deactivation when entering the emergency reporting interface.
- Continued availability during active emergency reporting restrictions.

**Note:** The Rescue Beacon generates a local audible distress signal. It does not automatically submit an emergency report or notify dispatchers.

### Voice-Based Reporting

- Up to 15 seconds of voice recording.
- Real-time audio waveform visualization.
- Recording duration indicator.
- Manual and automatic report submission.
- Category-specific reporting interface.
- Submission retry without requiring another recording when reporting remains available.

### Android Submission Feedback and Reporter Profile

SOS and incident escalation share the same loading spinner and confirmation dialog. While the spinner is active, the app blocks duplicate submissions. After Firestore confirms an escalation, the app closes the escalation form and shows **Escalation Submitted**. An escalation failure closes the spinner and returns to the existing error and retry flow. The existing cooldown still applies.

Reporter Profile shows **Reporting Activity** with **Total Reports**, **Resolved**, and **Escalations** alongside **Latest Emergency Report** and **Unresolved Incidents**. Lifetime restriction and suspension counts were removed from the profile display. If statistics fail to load, Reporting Activity shows its own error and Retry action. Incident lookup, SOS submission, and escalation run independently.

#### Reporting Activity Firestore Reads

Reporting Activity makes one server query on reports filtered by the signed-in reporter's UID. The app counts the returned reports, counts those with status `resolved`, and sums the recorded escalation counts. Legacy reports without an escalation summary contribute zero escalations.

This replaces the escalation sum query that failed with `FAILED_PRECONDITION: The query requires an index.` The owner-filtered query works with existing rules and avoids the additional composite index. It reads one document per matching report on each refresh and can consume more Firestore reads than an indexed aggregation for reporters with long histories. Statistics use a one-time query and add no persistent listener.

### Reporter Conduct Management System (RCMS)

SAFEsaSTI implements an automated Reporter Conduct Management System designed to discourage excessive reporting, prevent system abuse, and promote responsible use of campus emergency reporting resources.

The system evaluates reporting activity and applies appropriate reporting restrictions when necessary, supported by authoritative server-side validation and persistent restriction management.

#### Reporting Integrity

- Automated reporting activity evaluation.
- Progressive reporting restrictions.
- Server-side reporting eligibility validation.
- Protection against unauthorized restriction modifications.
- Persistent reporting restriction management.
- Automatic restoration of reporting access when applicable conditions are satisfied.
- Protection against duplicate submission attempts.
- Reporting activity recorded only after successful report submission.
- Permanent aggregate reporting statistics.

Cancelled, incomplete, and unsuccessful report submissions do not count as successfully accepted emergency reports.

#### Restricted Reporting Interface

The application automatically adjusts the emergency reporting interface when reporting access is temporarily unavailable.

- Visual indication of restricted reporting access.
- Disabled emergency reporting gestures during active restrictions.
- Prevention of unauthorized report submissions.
- Automatic interface restoration following successful eligibility verification.
- Continued access to the Rescue Beacon.
- Continued reception of emergency notifications, subject to connectivity and device permissions.

Reporting restrictions do not independently deactivate the user's verified account.

#### Restriction Reliability

- Authoritative server-side time validation.
- Protection against device clock manipulation.
- Persistent restriction state across application sessions.
- Local restriction evaluation to minimize unnecessary database requests.
- Server-side verification before restoring reporting access when required.
- Synchronization retry management.
- Conservative reporting access validation when authoritative information is unavailable.

The RCMS is intended as an operational abuse-prevention mechanism. Reporting statistics do not independently establish that a user has submitted a false emergency report or committed a disciplinary violation.

**Note:** If emergency reporting is unavailable during an actual emergency, users should contact authorized campus personnel or official emergency services through established communication channels.

### Push Notifications and Dispatcher Communication

Firebase Cloud Messaging enables authorized campus dispatchers to send emergency response updates and safety announcements directly to registered SAFEsaSTI users.

- Automated emergency status notifications.
- Incident-specific push notifications directed to individual reporters.
- Role-based broadcast notifications for students and faculty.
- General announcements for all subscribed users.
- Custom notification titles and messages.
- Predefined manual response updates and campus advisory templates.
- Foreground and background notification presentation.
- Automatic Firebase Cloud Messaging registration.
- Role-based notification topic subscription management.
- Firebase Installation ID-based reporter targeting.
- Authenticated dispatcher notification requests.
- Server-side notification validation and request cooldown.

#### Automated Emergency Notifications

The system automatically generates notifications based on emergency report submission and incident status transitions.

| Notification | Trigger |
|---|---|
| **Report Received** | An emergency report is successfully submitted to the system. |
| **Response Units Dispatched** | A dispatcher changes an incident from Pending to Responding. |
| **Incident Resolved** | A dispatcher changes an incident from Responding to Resolved. |

These notifications are generated by the backend without requiring dispatchers to manually compose or send messages.

The Report Received notification confirms successful system receipt of an emergency report. It does not indicate that a dispatcher has reviewed the report or assigned response units.

#### Automated Notification Reliability

- Immediate notification processing following successful database transactions.
- Independent notification processing states for each incident milestone.
- Scheduled fallback processing at one-minute intervals.
- Automatic retries for eligible temporary FCM quota rejections.
- Increasing retry delays and bounded retry attempts.
- Atomic notification claims to prevent duplicate processing.
- Protection against repeated incident status transitions.
- Suppression of outdated dispatch notifications for resolved incidents.
- Expiration handling for stale notification jobs.
- Persistent notification processing outcomes and attempt counters.
- Optimized Firestore queries for reduced backend resource consumption.

#### Notification Recipients

| Recipient | Purpose |
|---|---|
| Specific Reporter | Send updates to the device associated with a particular emergency report. |
| All Students | Distribute announcements to subscribed student devices. |
| All Faculty | Distribute announcements to subscribed faculty devices. |
| All Users | Broadcast general campus safety announcements to subscribed devices. |

#### Manual Notification Templates

- **Response Units Nearby** — Inform the reporter that response units are approaching their location.
- **Response Units Arrived** — Notify the reporter that response units have arrived.
- **Campus Emergency Advisory** — Distribute important campus safety announcements.
- **All Clear** — Inform users that an emergency situation has been cleared.

Dispatchers can also compose custom notifications based on the circumstances of an incident.

**Note:** Push notifications require an internet connection, appropriate device permissions, and successful FCM registration. Successful notification submission does not guarantee immediate delivery or confirmation that the recipient has read the message.

### Account Verification

- Student and faculty identification verification.
- School email-based OTP authentication.
- Persistent authenticated sessions.
- OTP expiration, resend cooldown, and request limits.
- Automatic role-based notification subscription management.
- Account-specific reporting activity and restriction management.

### Dispatcher Web Portal

A dedicated web-based interface for authorized campus dispatchers to manage emergency reports and coordinate response activities.

- Emergency report monitoring.
- Incident history and status management.
- Emergency voice recording playback.
- Response unit assignment.
- Incident location and description management.
- Incident resolution.
- Automated dispatch and resolution notifications.
- Atomic incident status transitions and notification job creation.
- Duplicate dispatch and resolution prevention.
- Dedicated push notification management interface.
- Incident-specific and role-based notification targeting.
- Predefined and customizable notification messages.
- Dispatcher authentication and authorization.

### Backend and Data Management

- Firebase Authentication.
- Cloud Firestore database.
- Firebase Cloud Messaging HTTP v1 API.
- Google Apps Script-based OTP and notification services.
- M4A audio recording and binary storage.
- Atomic submission of emergency reports, audio recordings, and associated reporting activity records.
- Firebase Installation ID association with emergency reports.
- Firestore security rules and data validation.
- Duplicate submission prevention.
- Server-side reporter and dispatcher authorization.
- Notification request cooldown and input validation.
- Independent notification processing states and attempt counters.
- Atomic notification claims using Firestore update-time preconditions.
- Immediate notification processing and scheduled fallback.
- Bounded automatic retries for eligible notification failures.
- Unified Firestore OR query for scheduled notification processing.
- Composite indexes for optimized notification job retrieval.
- Protection of backend-managed notification fields.
- Validated incident status transitions.
- Server-side reporting restriction enforcement.
- Persistent aggregate reporting statistics.
- Authoritative server-time synchronization.
- Account-specific local restriction caching.
- Optimized synchronization and retry management.
- Single-field index exemption for binary audio data.

## System Architecture

SAFEsaSTI consists of three primary components:

| Component | Responsibility |
|---|---|
| Android Reporter Application | Emergency reporting, voice recording, Rescue Beacon, reporting eligibility validation, and notification reception. |
| Dispatcher Web Portal | Incident monitoring, response coordination, and notification management. |
| Backend Services | Authentication, database management, OTP verification, reporting integrity enforcement, automated notification processing, and push notification delivery. |

### Emergency Reporting Workflow

1. A verified user accesses the emergency reporting interface, subject to reporting eligibility validation.
2. The user selects an emergency category.
3. The user records a voice message describing the emergency.
4. The application validates the report and reporting eligibility before submission.
5. The emergency report, audio recording, and associated reporting activity records are submitted atomically to Cloud Firestore.
6. The system requests automatic Report Received notification processing.
7. The dispatcher receives and reviews the emergency report through the web portal.
8. The dispatcher assigns response units and changes the incident status to Responding.
9. The system automatically processes the Response Units Dispatched notification.
10. The dispatcher may provide additional manual response updates when necessary.
11. The dispatcher marks the incident as Resolved.
12. The system automatically processes the Incident Resolved notification.

### Reporting Integrity Architecture

The Reporter Conduct Management System integrates client-side reporting eligibility checks with authoritative Firestore security rules.

The system maintains account-specific restriction information and aggregate reporting statistics while ensuring that accepted emergency reports remain consistent with their associated audio recordings and reporting activity records.

Report submission and associated reporting activity updates are committed within the same atomic transaction.

If a required validation fails, the transaction is rejected without partially committing its associated records.

Local restriction management improves application responsiveness and reduces unnecessary database activity. Server-side validation remains authoritative regardless of the application's local state.

### Automated Push Notification Workflow

1. The Android application registers with Firebase Cloud Messaging.
2. The application manages notification topic subscriptions based on the verified user's role.
3. Emergency reports include the reporter's Firebase Installation ID when available.
4. Successful report submission or incident status transitions initiate notification processing.
5. The Android application or dispatcher web portal submits an authenticated processing request to Google Apps Script.
6. The backend validates the requester's identity, authorization, and notification eligibility.
7. The backend atomically claims the corresponding notification job.
8. The backend submits the notification through the Firebase Cloud Messaging HTTP v1 API.
9. The notification processing outcome is recorded in Cloud Firestore.
10. A scheduled processor recovers eligible pending jobs and processes due retries when necessary.

### Manual Push Notification Workflow

1. An authenticated dispatcher selects a notification recipient.
2. The dispatcher selects a predefined template or composes a custom message.
3. The dispatcher web portal submits the notification request to Google Apps Script.
4. The backend verifies the dispatcher's identity and authorization.
5. The backend validates the notification content and recipient.
6. The backend submits the notification through the Firebase Cloud Messaging HTTP v1 API.
7. Firebase Cloud Messaging attempts delivery to the targeted device or subscribed notification topic.

### Notification Processing States

Automated notification jobs use independent processing states to track their lifecycle.

| State | Description |
|---|---|
| Pending | The notification is awaiting processing. |
| Processing | The notification has been claimed by the backend. |
| Retryable | A temporary failure occurred and the notification is eligible for retry. |
| Sent | Firebase Cloud Messaging has accepted the notification request. |
| Failed | The notification encountered a terminal failure or exhausted its retry attempts. |
| Uncertain | The backend could not conclusively determine the notification processing outcome. |
| Superseded | The notification is no longer relevant due to a subsequent incident status transition. |
| Expired | The notification has exceeded its permitted processing window. |

Not every notification type uses every processing state.

A Sent status indicates acceptance by Firebase Cloud Messaging and does not constitute confirmation of device delivery or recipient acknowledgment.

### Backend Resource Optimization

#### Automated Notification Processing

The scheduled notification processor consolidates report acknowledgment, dispatch, and resolution queries into a single Firestore OR query supported by composite indexes.

| Metric | Before Optimization | After Optimization |
|---|---|---|
| Scheduled queries per execution | 3 | 1 |
| Scheduled query requests per day | 4,320 | 1,440 |
| Scheduled triggers | 1 | 1 |
| Fallback interval | 1 minute | 1 minute |

The optimized implementation reduces scheduled Firestore query requests by approximately **66.7%** while retaining immediate notification processing, scheduled fallback, and automatic retry functionality.

This reduction applies to scheduled query requests rather than total billed Firestore document reads.

Initial idle performance testing recorded an average scheduled execution duration of approximately 1.52 seconds, corresponding to an estimated 36.6 minutes of daily trigger runtime at one execution per minute.

Actual resource consumption depends on report volume, notification activity, network conditions, and backend processing requirements.

#### Reporting Restriction Optimization

The RCMS implementation minimizes unnecessary Firestore operations through persistent local caching, trusted-time reuse, and synchronization management.

Optimization measures include:

- Reuse of valid trusted-time references when applicable.
- Local evaluation of active reporting restrictions.
- Reduced synchronization during ordinary application lifecycle events.
- Prevention of redundant synchronization requests within the active controller.
- Synchronization retry management.
- Local prevention of restricted reporting attempts.
- Atomic reporting activity updates.
- Persistent aggregate statistics without a separate restriction history collection.

| Optimization Metric | Expected Improvement |
|---|---|
| Direct RCMS reads during eligible cached-time startup | 50% reduction |
| Direct RCMS writes during eligible cached-time startup | 100% reduction |
| Ordinary application resume with valid restriction state | No additional direct RCMS database operations |
| Local restriction countdown updates | No database polling |
| Locally blocked reporting attempts | No additional direct RCMS database operations |

These figures are implementation-based estimates supported by functional verification of synchronization behavior. They do not represent independently measured Firestore billing or total application resource consumption.

Authoritative verification remains necessary whenever the application's trusted information is insufficient to establish reporting eligibility.

#### Firestore Storage and Index Optimization

Emergency voice recordings are stored as binary data in Cloud Firestore.

Automatic collection-scope indexing for the binary audio field has been disabled to reduce unnecessary index storage and maintenance overhead.

Existing composite indexes used by automated notification processing remain enabled.

The index exemption does not affect direct audio document retrieval or emergency voice recording playback.

Actual storage savings have not yet been independently measured.

## Download and Installation

**Development version: v0.5.0-beta**

[Download SAFEsaSTI APK](../../releases/latest)

The Releases section contains the latest published APK. The development version may include changes that have not yet been published as an APK release.

### System Requirements

- Android 7.0 or later.
- Active internet connection for account verification, emergency report submission, and push notification reception.
- Microphone access for voice-based reporting.
- Functional device speaker for Rescue Beacon playback.
- Registered student or faculty identification number and school email address.
- Google Play services for Firebase Cloud Messaging functionality.
- Notification permission on Android 13 and later for displaying push notifications and Rescue Beacon notification controls.

The Rescue Beacon does not require an active internet connection once initial account verification has been completed.

### Installation Guide

1. Download the APK from the Releases section.
2. Open the downloaded APK file.
3. Allow installation from the selected source if prompted.
4. Install and launch SAFEsaSTI.
5. Complete account verification.
6. Grant the necessary application permissions.
7. Allow notifications when prompted to receive emergency response updates and campus safety announcements.
8. Explore the emergency reporting interface and Rescue Beacon functionality.

## Technology Stack

| Technology | Purpose |
|---|---|
| Java | Android application development |
| XML | Android user interface |
| Android SDK | Native Android functionality |
| Android Studio | Development environment |
| Android Foreground Services | Background Rescue Beacon playback |
| Android MediaPlayer | Distress audio playback |
| Android Canvas and ValueAnimator | Custom wave animations |
| Android SharedPreferences | Persistent account-specific restriction caching |
| Android SystemClock | Monotonic elapsed-time evaluation |
| HTML | Dispatcher web portal structure |
| CSS | Dispatcher web portal styling |
| JavaScript | Dispatcher web portal functionality |
| Firebase Authentication | User and dispatcher authentication |
| Cloud Firestore | Report, audio, account, reporting activity, and notification processing data storage |
| Firebase Cloud Messaging | Push notification delivery |
| Firebase Installations | Installation-based notification targeting |
| Google Apps Script | OTP verification and notification backend |
| Google Apps Script Triggers | Scheduled notification recovery and retry processing |
| FCM HTTP v1 API | Server-side notification submission |
| Firestore REST API | Backend database operations |
| Firestore Transactions | Atomic report submission and incident status transitions |
| Firestore Security Rules | Authorization, reporting integrity, and authoritative restriction enforcement |
| Firestore Server Timestamps | Authoritative time validation |
| Firestore Composite Indexes | Optimized scheduled notification queries |
| Firestore Index Exemptions | Reduced unnecessary binary data indexing |
| Google OAuth 2.0 | Authorized backend API requests |
| OkHttp | Android API communication |
| Git and GitHub | Version control |

## Testing and Reliability

The reporter application has undergone functional testing covering authentication, emergency selection, recording, submission, audio integrity, and failure recovery.

The redesigned emergency reporting workflow passed 40 runtime checks, including simulated submission failure and retry scenarios.

The Rescue Beacon UX passed an additional 10 regression checks on a physical Android device, covering:

- Long-press activation and deactivation.
- Inward and outward wave animations.
- Early release and drag cancellation.
- Playback-state synchronization.
- Application lifecycle handling.
- Compatibility with existing emergency reporting gestures.

### Android Reporting Activity and Escalation Regression Testing

All 11 manual regression tests passed. The debug and escalation test APKs built successfully, debug lint and all six existing unit tests passed, and `git diff --check` reported no whitespace errors.

### Firebase Cloud Messaging Integration Testing

The notification system has undergone integration testing covering:

- Firebase Cloud Messaging registration on a physical Android device.
- Firebase Installation ID retrieval and storage.
- Emergency report association with Firebase Installation IDs.
- Student notification topic subscriptions.
- Google Apps Script integration with the FCM HTTP v1 API.
- Backend notification submission.
- Dispatcher authentication and authorization during notification submission.
- End-to-end notification submission from the dispatcher web portal.
- Successful push notification reception on an Android device.
- Foreground and background notification presentation.
- Student broadcast notification delivery.

### Automated Notification Integration Testing

The automated notification system has undergone functional and reliability testing covering:

- Immediate Report Received notification delivery.
- Immediate Response Units Dispatched notification delivery.
- Immediate Incident Resolved notification delivery.
- Compatibility with previously responding incidents.
- Scheduled notification fallback.
- Simulated FCM quota rejection and dispatch retry recovery.
- Duplicate dispatch prevention.
- Duplicate resolution prevention.
- Completed notification job replay protection.
- Manual notification regression testing.
- Unified Firestore query execution.
- Scheduled processor runtime and quota consumption measurement.

### Reporter Conduct Management System Testing

The RCMS has undergone functional, security-oriented, and application integration testing covering:

- Successful emergency report activity tracking.
- Progressive reporting restriction enforcement.
- Prevention of restricted reporting gestures.
- Restricted reporting interface presentation.
- Automatic reporting access restoration.
- Persistent reporting restriction state.
- Device clock manipulation resistance.
- Application force-stop and reopening.
- Device restart recovery in earlier implementation testing.
- Application data clearing and reinstallation recovery.
- Offline restriction handling.
- Automatic reporting cycle recovery using controlled test data.
- Preservation of aggregate reporting statistics.
- Unauthorized restriction document deletion prevention.
- Cross-account access protection.
- Cancelled and incomplete report handling.
- Failed submission handling.
- Continued Rescue Beacon functionality during reporting restrictions.
- Continued notification reception during reporting restrictions.
- Compatibility with dispatcher report monitoring and incident management.
- Emergency audio recording integrity.

A comprehensive functional integration test completed 42 verification checks covering authentication, emergency reporting, RCMS enforcement, Rescue Beacon functionality, notifications, dispatcher operations, and reporting access recovery.

These results demonstrate successful functional behavior under the tested conditions and do not constitute comprehensive security certification.

### RCMS Optimization Testing

Targeted testing of the optimized reporting restriction controller verified:

- Trusted-time reuse during eligible application startup.
- Reduced synchronization during ordinary application resumes.
- Active reporting restriction persistence following application reopening.
- Local restriction countdown continuity.
- Authoritative verification upon restriction expiration.
- Restoration of reporting access following successful verification.
- Preservation of reporting activity records during synchronization.
- Continued Rescue Beacon functionality during the tested restriction scenarios.

Firestore index configuration was also verified, including continued emergency voice recording playback following the binary audio index exemption.

Additional post-optimization lifecycle, retry, and comprehensive regression testing remains outstanding.

### Backend Performance Testing

Six observed idle scheduled executions produced the following results:

| Metric | Observed Result |
|---|---|
| Completed executions | 6 out of 6 |
| Average execution duration | 1.523 seconds |
| Fastest execution | 0.880 seconds |
| Slowest execution | 3.031 seconds |
| Projected daily trigger runtime | 36.6 minutes |
| Projected usage of 90-minute runtime allowance | Approximately 41% |

These measurements represent a limited idle testing sample and do not constitute sustained load testing or a guarantee of remaining within service quotas.

### Further Testing Requirements

Additional testing is required to evaluate:

- Resolution-specific retry failures.
- Simultaneous backend notification claims.
- Unauthorized notification processing requests.
- Permanent FCM rejection handling.
- Retry exhaustion.
- Faculty and general broadcast delivery.
- Compatibility across additional Android devices.
- Notification behavior under varying network conditions.
- Sustained backend performance under increased report volumes.
- Advanced Firestore transaction security.
- Automated security rule verification using an isolated testing environment.
- Concurrent emergency report submissions across multiple devices.
- Extended reporting restriction endurance.
- Post-optimization device restart behavior.
- Synchronization retry behavior under prolonged connectivity failures.
- Comprehensive post-optimization regression testing.
- Actual Firestore resource consumption and storage savings.

These results demonstrate successful functional and integration testing under the tested conditions. Real-world emergency response effectiveness requires further evaluation.

## Version History

### v0.5.0-beta — Reporter Conduct Management Update

- Introduced the Reporter Conduct Management System (RCMS).
- Implemented automated reporting activity evaluation.
- Introduced progressive reporting restrictions.
- Added restricted emergency reporting interface states.
- Implemented reporting eligibility validation before emergency report submission.
- Added authoritative server-side reporting restriction enforcement.
- Introduced persistent account-specific restriction management.
- Implemented protection against device clock manipulation.
- Added automatic reporting access restoration.
- Introduced permanent aggregate reporting statistics.
- Integrated reporting activity updates into atomic emergency report transactions.
- Strengthened Firestore security rules for reporting activity validation.
- Added protection against unauthorized reporting record modifications.
- Preserved Rescue Beacon functionality during reporting restrictions.
- Preserved emergency notification reception during reporting restrictions.
- Optimized trusted-time synchronization through local reference reuse.
- Reduced unnecessary database requests during application lifecycle events.
- Implemented synchronization retry management.
- Optimized Firestore indexing for binary emergency audio recordings.
- Preserved existing automated notification processing and dispatcher functionality.
- Completed RCMS functional integration and targeted optimization testing.

### v0.4.0-beta — Automated Emergency Notifications Update

- Introduced automatic Report Received notifications.
- Introduced automatic Response Units Dispatched notifications.
- Introduced automatic Incident Resolved notifications.
- Implemented foreground notification presentation.
- Added immediate Android-triggered acknowledgment processing.
- Implemented atomic dispatch and resolution transactions.
- Introduced independent notification processing states.
- Added scheduled notification fallback.
- Implemented bounded automatic retries for eligible temporary failures.
- Added atomic notification claims and duplicate processing protection.
- Introduced stale notification suppression and expiration handling.
- Removed redundant manual notification templates for automated incident milestones.
- Retained manual response updates and campus-wide announcements.
- Strengthened Firestore security rules for incident status transitions.
- Protected backend-managed notification processing fields.
- Consolidated scheduled notification queries into a single Firestore OR query.
- Added composite indexes for optimized notification job retrieval.
- Reduced scheduled Firestore query requests by approximately 66.7%.
- Completed initial automated notification integration, retry recovery, and duplicate prevention testing.

### v0.3.0-beta — Dispatcher Communication Update

- Integrated Firebase Cloud Messaging.
- Introduced dispatcher-to-reporter push notifications.
- Added a dedicated notification management interface to the dispatcher web portal.
- Implemented incident-specific notification targeting.
- Introduced student, faculty, and general notification broadcasts.
- Added seven predefined emergency response notification templates.
- Implemented customizable notification titles and messages.
- Integrated Firebase Installation ID storage with emergency reports.
- Implemented role-based notification topic subscription management.
- Developed a Google Apps Script notification backend.
- Integrated the Firebase Cloud Messaging HTTP v1 API.
- Implemented server-side dispatcher authentication and authorization.
- Added notification request validation and cooldown.
- Successfully completed initial website-to-Android notification integration testing.

### v0.2.0-beta — Rescue Beacon Update

- Introduced the offline Rescue Beacon.
- Added three-second hold activation and deactivation gestures.
- Implemented background distress audio playback.
- Introduced alternating ringing and silence intervals.
- Added inward gray and outward red wave animations.
- Improved distress audio for mobile speakers.
- Refined the emergency reporting interface.
- Passed all 10 Rescue Beacon UX regression checks.

### v0.1.0-beta — Initial Beta Release

- Student and faculty account verification.
- Gesture-based emergency category selection.
- Voice-based emergency reporting.
- Firebase authentication and database integration.
- Atomic report and audio submission.
- Submission failure recovery.
- Initial reporter application runtime testing.

## Privacy and Data Handling

SAFEsaSTI processes identification details, authentication information, emergency report details, voice recordings, Firebase Installation IDs, and reporting activity information to support its intended functionality.

Firebase Installation IDs are associated with emergency reports to enable targeted notifications to the reporting device.

Notification requests are processed through a backend service that verifies requester identity and authorization before submitting messages to Firebase Cloud Messaging.

Automated notification processing outcomes, attempt counters, and timestamps are stored alongside their corresponding emergency reports to support notification recovery, duplicate prevention, and backend monitoring.

The Reporter Conduct Management System maintains account-associated reporting activity records and aggregate reporting statistics to support reporting integrity and abuse prevention.

Account-specific restriction information is cached locally to improve application responsiveness and reduce unnecessary database requests.

Firestore security rules restrict client access to sensitive data and protect backend-managed notification processing fields and reporting activity records from unauthorized modification.

Reporting activity statistics are operational records and do not independently constitute evidence of misconduct or false emergency reporting.

Role-based broadcast notifications are intended for general campus safety announcements and must not contain confidential incident details or sensitive personal information.

The Rescue Beacon operates locally on the device and does not independently transmit personal information, location data, or emergency reports.

Testers should avoid submitting sensitive personal information or recordings involving actual emergencies during beta testing.

## Known Limitations

- Emergency reporting and push notification delivery require an active internet connection.
- Notification delivery may be affected by device permissions, network availability, battery optimization, and operating system restrictions.
- Successful notification submission does not guarantee delivery or recipient acknowledgment.
- Exactly-once notification delivery and notification delivery order cannot be guaranteed.
- Scheduled notification recovery is subject to Apps Script and Firestore service quotas.
- Automatic retries are limited to eligible failures and predefined retry attempts.
- Foreground notification presentation requires broader device and operating system compatibility testing.
- Automated notification processing outcomes are stored with reports, but a complete persistent manual notification history is not yet implemented.
- Role-based notification topics are intended for non-confidential announcements and are not an independent access-control mechanism.
- Rescue Beacon effectiveness depends on device hardware and environmental conditions.
- Emergency reporting access may remain unavailable while authoritative eligibility verification is pending.
- Reporting restrictions may affect legitimate emergency reporting, requiring established alternative emergency communication channels.
- Advanced reporting integrity security and concurrent submission testing remain incomplete.
- Additional backend abuse-prevention hardening is required before production deployment.
- Synchronization reliability under prolonged connectivity failures requires further evaluation.
- Backend performance measurements are based on limited prototype testing.
- Database optimization estimates do not constitute independently measured billing results.
- The application remains an academic prototype and is not deployed as an official campus emergency response system.

## Disclaimer

SAFEsaSTI is currently an academic project under development.

The downloadable beta is intended for demonstration and testing purposes only. Emergency reports submitted through this version do not dispatch actual emergency responders.

Push notifications, response updates, and campus safety advisories distributed through the beta are intended for demonstration and testing purposes and should not be interpreted as official emergency instructions.

Automated notification processing is designed to improve communication reliability but does not guarantee immediate delivery, emergency response, or recipient acknowledgment.

The Reporter Conduct Management System is designed to promote responsible reporting and discourage system abuse. It does not independently determine whether an emergency is genuine or whether a user has committed misconduct.

The Rescue Beacon is a supplementary audible distress signaling feature. Its effectiveness depends on device hardware, battery availability, speaker volume, surrounding noise, and environmental conditions.

Avoid activating the Rescue Beacon near another person's ears or in situations where its use may cause unnecessary alarm.

If emergency reporting is unavailable, contact authorized campus personnel or official emergency services through established communication channels.

This application is not a replacement for official emergency services or established campus emergency procedures.

## Feedback

Feedback, bug reports, and suggestions are welcome.

Please use the GitHub Issues section to report problems or recommend improvements. Do not include personal identification details, OTP codes, authentication tokens, Firebase Installation IDs, or sensitive recordings in public issues.

---

**SAFEsaSTI — Simplifying emergency reporting for a safer campus.**
