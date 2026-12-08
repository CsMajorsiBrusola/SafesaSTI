# SAFEsaSTI

**A faster and simpler way to report campus emergencies, receive response updates, and signal for help.**

![Platform](https://img.shields.io/badge/Platform-Android-green)
![Language](https://img.shields.io/badge/Language-Java-orange)
![Backend](https://img.shields.io/badge/Backend-Firebase-yellow)
![Messaging](https://img.shields.io/badge/Messaging-Firebase%20Cloud%20Messaging-orange)
![Status](https://img.shields.io/badge/Status-Beta-blue)
![Version](https://img.shields.io/badge/Version-0.6.0--beta-blue)

## About the Project

SAFEsaSTI is an Android-based campus emergency reporting and response coordination system designed for the students and faculty of STI College Ortigas-Cainta.

The application simplifies emergency reporting through an intuitive gesture-based interface and voice recording system, reducing the need to type lengthy descriptions during critical situations.

SAFEsaSTI integrates emergency reporting, incident escalation, dispatcher communication, automated push notifications, reporter conduct management, emergency hotline access, and offline audible distress signaling into a unified platform.

The system is developed as an academic project with the goal of improving campus safety, emergency communication, reporting integrity, and response coordination.

## Download

### Latest Release — v0.6.0-beta

[**SAFEsaSTI-v0.6.0-beta.apk**](https://github.com/CsMajorsiBrusola/SafesaSTI/releases/download/v0.6.0-beta/SAFEsaSTI-v0.6.0-beta.apk)

[View All Releases](https://github.com/CsMajorsiBrusola/SafesaSTI/releases)

**Release status:** Beta — Academic Demonstration and Testing

## Key Features

### Gesture-Based Emergency Reporting

Quickly select an emergency category by dragging the SOS button in the corresponding direction:

- 🟡 **Medical** — Drag left.
- 🟢 **Fire & Rescue** — Drag up.
- 🔵 **Security** — Drag right.

The redesigned emergency reporting interface features:

- Minimalist SOS interface.
- Directional emergency category indicators.
- Category-specific visual transitions.
- Accessible footer navigation.
- Clear separation between emergency reporting and supplementary features.
- Gesture cancellation and accidental activation protection.

### Voice-Based Reporting

- Up to 15 seconds of voice recording.
- Real-time audio waveform visualization.
- Recording duration indicator.
- Manual and automatic report submission.
- Category-specific reporting interface.
- Submission confirmation and loading feedback.
- Duplicate submission protection.
- Submission retry without requiring another recording when reporting remains available.

### Existing Incident Detection

Before initiating a new emergency report, the application checks for existing unresolved incidents associated with the authenticated reporter and selected emergency category.

- Detects matching Pending and Responding incidents.
- Displays relevant incident information.
- Supports selection between multiple unresolved incidents.
- Allows users to escalate an existing incident.
- Allows users to submit a separate emergency report when necessary.
- Excludes resolved incidents from escalation eligibility.
- Restricts incident access to authorized users.

This feature helps reduce unnecessary duplicate reports while preserving the ability to report separate emergencies.

### Incident Escalation System

The Incident Escalation System allows reporters to communicate changes in an existing emergency without submitting another full emergency report.

Escalations may be used to communicate worsening conditions, additional emergency information, or increased urgency.

#### Escalation Features

- Escalation of Pending and Responding incidents.
- Predefined escalation reasons.
- Optional voice recording.
- Independent escalation rate limiting.
- Per-incident escalation management.
- Critical escalation handling.
- Persistent escalation history.
- Dispatcher acknowledgment tracking.
- Duplicate escalation submission protection.
- Transaction-based escalation processing.
- Continued escalation access during RCMS reporting restrictions.

#### Escalation Priorities

| Priority | Description |
|---|---|
| High | Additional information or concerns regarding an existing emergency. |
| Urgent | Changes requiring increased dispatcher attention. |
| Critical | Immediate threats to life or rapidly worsening emergency conditions. |

Critical escalations receive distinct priority handling while retaining safeguards against repeated submission abuse.

Escalations do not count as newly submitted emergency reports and do not independently increase RCMS reporting penalties.

Resolved incidents cannot receive new escalations.

#### Dispatcher Acknowledgment

Authorized dispatchers can review and acknowledge incident escalations through the dispatcher web portal.

The system maintains:

- Latest escalation priority.
- Total escalation count.
- Unacknowledged escalation count.
- Escalation reasons.
- Associated voice recordings when provided.
- Escalation timestamps.
- Dispatcher acknowledgment records.

Acknowledgment confirms that an escalation has been reviewed through the system. It does not independently confirm that emergency responders have arrived.

### Rescue Beacon

An offline audible distress signaling feature designed for situations where individuals may be trapped, unable to communicate, or in need of nearby assistance.

- Hold the SOS button for three seconds to activate the Rescue Beacon.
- Hold the SOS button again for three seconds to deactivate it.
- Operates without an internet connection after initial account verification.
- High-intensity dual-tone distress audio designed for mobile speakers.
- Alternating ringing and silence intervals.
- Background audio playback, including when the device screen is locked.
- Inward gray wave animations during activation and deactivation gestures.
- Outward red wave animations during distress audio playback.
- Haptic feedback upon successful gesture completion.
- Notification-based deactivation when available.
- Automatic cancellation when the user releases early or begins dragging.
- Continued availability during emergency reporting restrictions.

**Note:** The Rescue Beacon generates a local audible distress signal. It does not automatically submit an emergency report, transmit the user's location, or notify dispatchers.

### Emergency Hotlines

Provides convenient access to supplementary emergency communication channels.

- National emergency hotline.
- Local fire station contact information.
- Local police station contact information.
- Native Android phone dialer integration.
- Manual call confirmation through the device's phone interface.
- Accessible directly from the main application interface.

SAFEsaSTI does not automatically place emergency calls.

Emergency hotline availability and call connectivity depend on the device, telecommunications provider, and corresponding emergency service.

### Reporter Profile

The Reporter Profile provides account information and an overview of the reporter's emergency reporting activity.

#### Reporting Activity

- Total Reports.
- Resolved Reports.
- Total Escalations.
- Latest Emergency Report.
- Unresolved Incidents.

Reporting statistics are retrieved independently from emergency reporting and escalation operations.

Legacy emergency reports without escalation records are handled without requiring historical data migration.

The Reporter Profile does not publicly display internal disciplinary classifications, restriction thresholds, or lifetime restriction and suspension counts.

### Reporter Conduct Management System (RCMS)

SAFEsaSTI incorporates an automated Reporter Conduct Management System designed to promote responsible emergency reporting, discourage system abuse, and preserve emergency response resources.

The system evaluates reporting activity and applies appropriate reporting restrictions when necessary.

#### Reporting Integrity

- Automated reporting activity evaluation.
- Progressive reporting restrictions.
- Temporary reporting suspension.
- Server-side reporting eligibility validation.
- Persistent account-specific restriction management.
- Automatic reporting access restoration when applicable.
- Protection against unauthorized restriction modifications.
- Protection against duplicate submission attempts.
- Reporting activity recorded only after successful report submission.
- Persistent aggregate reporting statistics.

Cancelled, incomplete, and unsuccessful submissions do not count as successfully accepted emergency reports.

#### Restricted Reporting Interface

During active reporting restrictions, the application automatically adjusts the emergency reporting interface.

- Visual indication of unavailable reporting access.
- Disabled new emergency reporting gestures.
- Prevention of unauthorized report submissions.
- Automatic interface restoration following successful eligibility verification.
- Continued access to eligible incident escalations.
- Continued access to the Rescue Beacon.
- Continued access to emergency hotlines.
- Continued reception of emergency notifications, subject to connectivity and device permissions.

Reporting restrictions do not independently deactivate the user's verified account.

#### Restriction Reliability

- Authoritative server-side time validation.
- Protection against device clock manipulation.
- Persistent restriction state across application sessions.
- Account-specific local restriction caching.
- Optimized synchronization and retry management.
- Server-side verification before restoring reporting access when required.
- Conservative reporting access validation when authoritative information is unavailable.

Internal restriction thresholds and recovery conditions are intentionally not publicly documented to discourage circumvention.

The RCMS is an operational abuse-prevention mechanism. Reporting statistics do not independently establish that a user has submitted a false emergency report or committed a disciplinary violation.

### Push Notifications and Dispatcher Communication

Firebase Cloud Messaging enables authorized campus dispatchers to communicate directly with registered SAFEsaSTI users.

- Automated emergency status notifications.
- Incident-specific push notifications.
- Role-based student and faculty broadcasts.
- General campus safety announcements.
- Custom notification titles and messages.
- Predefined emergency response templates.
- Foreground and background notification presentation.
- Automatic Firebase Cloud Messaging registration.
- Role-based notification topic subscription management.
- Firebase Installation ID-based reporter targeting.
- Authenticated dispatcher notification requests.
- Server-side notification validation.

#### Automated Emergency Notifications

| Notification | Trigger |
|---|---|
| Report Received | Successful emergency report submission. |
| Response Units Dispatched | Incident status changes from Pending to Responding. |
| Incident Resolved | Incident status changes from Responding to Resolved. |

These notifications are generated automatically without requiring dispatchers to manually compose messages.

The Report Received notification confirms successful system receipt. It does not indicate that a dispatcher has reviewed the report or assigned response units.

#### Automated Notification Reliability

- Immediate notification processing.
- Independent notification processing states.
- Scheduled fallback processing.
- Automatic retries for eligible temporary failures.
- Atomic notification claims.
- Duplicate notification processing protection.
- Stale notification suppression.
- Notification job expiration handling.
- Persistent processing outcomes and attempt counters.
- Optimized Firestore queries.

#### Notification Recipients

| Recipient | Purpose |
|---|---|
| Specific Reporter | Incident-specific emergency response updates. |
| All Students | Announcements for subscribed student devices. |
| All Faculty | Announcements for subscribed faculty devices. |
| All Users | General campus safety announcements. |

#### Manual Notification Templates

- Response Units Nearby.
- Response Units Arrived.
- Campus Emergency Advisory.
- All Clear.

Dispatchers can also compose custom notifications.

**Note:** Successful notification submission does not guarantee immediate device delivery or recipient acknowledgment.

### Account Verification

- Student and faculty identification verification.
- School email-based OTP authentication.
- Persistent authenticated sessions.
- OTP expiration and request safeguards.
- Role-based notification subscription management.
- Account-specific reporting activity management.
- Authenticated access to emergency reports and escalations.

### Dispatcher Web Portal

A dedicated web-based interface for authorized campus dispatchers to manage emergency reports and coordinate response activities.

- Emergency report monitoring.
- Emergency category analytics.
- Incident history and status management.
- Emergency voice recording playback.
- Response unit assignment.
- Incident location and description management.
- Incident escalation monitoring.
- Escalation history and voice recording playback.
- Escalation priority indicators.
- Dispatcher acknowledgment tracking.
- Incident resolution.
- Automated dispatch and resolution notifications.
- Dedicated push notification management interface.
- Incident-specific and role-based notification targeting.
- Dispatcher authentication and authorization.

### Backend and Data Management

- Firebase Authentication.
- Cloud Firestore database.
- Firebase Cloud Messaging HTTP v1 API.
- Google Apps Script-based OTP and notification services.
- M4A audio recording and binary storage.
- Atomic emergency report and reporting activity transactions.
- Transaction-based incident escalation processing.
- Persistent escalation history.
- Idempotent submission handling.
- Firestore security rules and data validation.
- Reporter ownership verification.
- Server-side reporter and dispatcher authorization.
- Validated incident status transitions.
- Atomic dispatcher acknowledgment processing.
- Server-side reporting restriction enforcement.
- Authoritative server-time synchronization.
- Independent notification processing states.
- Immediate notification processing and scheduled fallback.
- Bounded automatic notification retries.
- Optimized Firestore queries and composite indexes.
- Binary audio index exemptions.

## System Architecture

SAFEsaSTI consists of three primary components:

| Component | Responsibility |
|---|---|
| Android Reporter Application | Emergency reporting, voice recording, incident escalation, Rescue Beacon, emergency hotlines, reporting eligibility validation, and notification reception. |
| Dispatcher Web Portal | Emergency monitoring, response coordination, escalation acknowledgment, incident management, and notification management. |
| Backend Services | Authentication, database management, OTP verification, reporting integrity enforcement, escalation validation, and automated notification processing. |

### Emergency Reporting Workflow

1. A verified user accesses the emergency reporting interface.
2. The user selects an emergency category.
3. The application validates reporting eligibility and checks for existing matching incidents.
4. If an existing incident is detected, the user may escalate it or submit a separate report when eligible.
5. The user records a voice message describing the emergency.
6. The application validates the report before submission.
7. The emergency report, audio recording, and associated reporting activity records are submitted atomically to Cloud Firestore.
8. The system initiates automatic Report Received notification processing.
9. The dispatcher reviews the emergency report through the web portal.
10. The dispatcher assigns response units and changes the incident status to Responding.
11. The system processes the Response Units Dispatched notification.
12. The reporter may escalate the incident when necessary.
13. The dispatcher reviews and acknowledges escalations.
14. The dispatcher marks the incident as Resolved.
15. The system processes the Incident Resolved notification.

### Incident Escalation Workflow

1. The reporter selects an existing unresolved incident.
2. The reporter selects an escalation reason.
3. The application determines the corresponding escalation priority.
4. The reporter may provide an additional voice recording.
5. The application validates escalation eligibility.
6. The escalation is submitted using a transaction-based operation.
7. The backend validates incident ownership, account eligibility, incident status, and submission integrity.
8. The escalation history and associated incident summary are updated.
9. The dispatcher reviews the escalation.
10. The dispatcher acknowledges the escalation through the web portal.
11. The system updates the corresponding acknowledgment records.

Escalation processing remains independent from new emergency report submission and RCMS reporting restrictions.

### Incident Lifecycle

| Status | Description |
|---|---|
| Pending | The emergency report has been submitted and is awaiting response coordination. |
| Responding | Response units have been assigned or dispatched. |
| Resolved | The dispatcher has marked the incident as resolved. |

Pending and Responding incidents remain eligible for escalation, subject to applicable validation.

### Reporting Integrity Architecture

The Reporter Conduct Management System integrates client-side eligibility checks with authoritative Firestore security rules.

Emergency report submission and associated reporting activity updates are committed within the same atomic transaction.

If a required validation fails, the transaction is rejected without partially committing its associated records.

Local restriction management improves responsiveness and reduces unnecessary database activity. Server-side validation remains authoritative regardless of the application's local state.

### Automated Push Notification Workflow

1. The Android application registers with Firebase Cloud Messaging.
2. The application manages notification subscriptions based on the verified user's role.
3. Emergency reports include the reporter's Firebase Installation ID when available.
4. Successful report submission or incident status transitions initiate notification processing.
5. The Android application or dispatcher web portal submits an authenticated processing request to Google Apps Script.
6. The backend validates requester identity, authorization, and notification eligibility.
7. The backend atomically claims the notification job.
8. The notification is submitted through the Firebase Cloud Messaging HTTP v1 API.
9. The processing outcome is recorded in Cloud Firestore.
10. Scheduled fallback processing recovers eligible pending jobs and due retries.

### Notification Processing States

| State | Description |
|---|---|
| Pending | Awaiting notification processing. |
| Processing | Claimed by the backend for processing. |
| Retryable | Eligible for another processing attempt. |
| Sent | Accepted by Firebase Cloud Messaging. |
| Failed | Terminal failure or retry exhaustion. |
| Uncertain | Processing outcome could not be conclusively determined. |
| Superseded | No longer relevant due to a subsequent incident status transition. |
| Expired | Permitted processing window has elapsed. |

Not every notification type uses every processing state.

A Sent status indicates acceptance by Firebase Cloud Messaging rather than confirmed device delivery.

## Backend Resource Optimization

SAFEsaSTI incorporates resource optimization strategies intended to reduce unnecessary backend operations and improve application responsiveness.

### Notification Processing Optimization

The scheduled notification processor consolidates report acknowledgment, dispatch, and resolution queries into a single Firestore OR query supported by composite indexes.

| Metric | Before | After |
|---|---:|---:|
| Scheduled queries per execution | 3 | 1 |
| Scheduled query requests per day | 4,320 | 1,440 |
| Scheduled triggers | 1 | 1 |

The optimized implementation reduces scheduled Firestore query requests by approximately 66.7%.

This reduction applies to scheduled query requests rather than total billed Firestore document reads.

### Additional Optimizations

- Trusted-time reference reuse.
- Account-specific restriction caching.
- Reduced synchronization during ordinary application lifecycle events.
- One-time Reporter Profile statistics queries.
- On-demand escalation history retrieval.
- Paginated escalation history.
- On-demand audio retrieval.
- Binary audio index exemptions.
- Targeted Firestore document updates.
- Transaction-based duplicate submission prevention.

Resource optimization does not eliminate service quotas, storage costs, or the need for additional load testing.

## System Requirements

- Android 7.0 (API Level 24) or later.
- Active internet connection for account verification, emergency reporting, incident escalation, and push notifications.
- Microphone access for voice recording.
- Functional device speaker for Rescue Beacon playback.
- Registered student or faculty identification number.
- Valid school-associated email address.
- Google Play services for Firebase Cloud Messaging functionality.
- Notification permission on Android 13 and later.
- Compatible phone dialer for emergency hotline integration.

The Rescue Beacon does not require an active internet connection after initial account verification.

## Installation Guide

1. Download the latest APK from the Releases section.
2. Open the downloaded APK file.
3. Allow installation from the selected source if prompted.
4. Install and launch SAFEsaSTI.
5. Complete account verification.
6. Grant the necessary application permissions.
7. Allow notifications when prompted.
8. Explore the emergency reporting interface and supplementary features.

## Technology Stack

| Technology | Purpose |
|---|---|
| Java | Android application development |
| XML | Android user interface |
| Android SDK | Native Android functionality |
| Android Studio | Development environment |
| Android Foreground Services | Background Rescue Beacon playback |
| Android MediaPlayer | Distress audio playback |
| Android Canvas and ValueAnimator | Custom animations |
| Android SharedPreferences | Persistent local restriction caching |
| Android SystemClock | Monotonic elapsed-time evaluation |
| Android Intents | Native phone dialer integration |
| HTML | Dispatcher web portal structure |
| CSS | Dispatcher web portal styling |
| JavaScript | Dispatcher web portal functionality |
| Firebase Authentication | Reporter and dispatcher authentication |
| Cloud Firestore | Emergency reports, accounts, escalations, audio, and reporting activity |
| Firebase Cloud Messaging | Push notification delivery |
| Firebase Installations | Installation-based notification targeting |
| Google Apps Script | OTP verification and notification backend |
| Google Apps Script Triggers | Scheduled notification recovery |
| FCM HTTP v1 API | Server-side notification submission |
| Firestore REST API | Backend database operations |
| Firestore Transactions | Atomic report, escalation, and acknowledgment processing |
| Firestore Security Rules | Authorization and data integrity enforcement |
| Firestore Server Timestamps | Authoritative time validation |
| Firestore Composite Indexes | Optimized database queries |
| Firestore Index Exemptions | Reduced unnecessary binary data indexing |
| Google OAuth 2.0 | Authorized backend API requests |
| OkHttp | Android API communication |
| Git and GitHub | Version control |

## Testing and Reliability

SAFEsaSTI has undergone functional, integration, regression, and security-oriented testing throughout its development.

### Emergency Reporting and Rescue Beacon

Previous testing included:

- 40 emergency reporting runtime verification checks.
- 10 Rescue Beacon UX regression checks.
- Voice recording and audio integrity verification.
- Submission failure and retry recovery.
- Gesture activation and cancellation.
- Application lifecycle handling.
- Background Rescue Beacon playback.

### Reporter Conduct Management System

Testing covered:

- Progressive reporting restriction enforcement.
- Temporary reporting suspension.
- Reporting access restoration.
- Application restart and force-stop recovery.
- Device restart recovery.
- Application data clearing and reinstallation recovery.
- Offline restriction handling.
- Device clock manipulation resistance.
- Cross-account access protection.
- Continued Rescue Beacon functionality.
- Continued notification reception.
- Continued incident escalation availability.
- Preservation of reporting activity records.

An earlier comprehensive functional integration test completed 42 verification checks.

### Existing Incident Detection

Testing verified:

- Detection of matching Pending incidents.
- Detection of matching Responding incidents.
- Exclusion of resolved incidents.
- Exclusion of unrelated emergency categories.
- Selection between multiple matching incidents.
- Reporter-specific incident ownership.
- Continued new report submission when eligible.

### Incident Escalation System

Testing verified:

- Escalation submission and history persistence.
- Progressive escalation rate limiting.
- Critical escalation handling.
- Independent per-incident escalation management.
- Escalation persistence across application restarts.
- Optional voice recording.
- Duplicate submission protection.
- Concurrent escalation submission safeguards.
- Continued escalation during RCMS restrictions.
- Prevention of escalation on resolved incidents.
- Cross-account access protection.
- Preservation of existing emergency reporting functionality.

### Firestore Security Rule Testing

An isolated Firebase Emulator test suite completed 20 out of 20 security and transaction verification cases.

Testing covered:

- Unauthorized access prevention.
- Reporter ownership validation.
- Cross-account access protection.
- Dispatcher authorization.
- Escalation transaction validation.
- Duplicate and concurrent submission protection.
- Escalation eligibility enforcement.
- Resolved incident protection.
- Unauthorized audio access prevention.

These results demonstrate successful behavior under the tested conditions and do not constitute comprehensive security certification.

### Firebase Cloud Messaging Testing

Testing covered:

- Firebase Cloud Messaging registration.
- Firebase Installation ID retrieval.
- Reporter-specific notification targeting.
- Student notification broadcasts.
- Dispatcher-to-reporter communication.
- Automated report receipt notifications.
- Automated dispatch notifications.
- Automated resolution notifications.
- Scheduled fallback processing.
- Eligible notification retry recovery.
- Duplicate notification processing prevention.
- Foreground and background notification presentation.
- Notification visibility on supported Android devices.

Notification delivery has also been evaluated under different mobile data and hotspot configurations.

Delivery reliability may vary depending on network conditions, device configuration, and operating system restrictions.

### Backend Performance Testing

An earlier limited sample of six idle scheduled executions produced the following results:

| Metric | Observed Result |
|---|---|
| Completed executions | 6/6 |
| Average execution duration | 1.523 seconds |
| Fastest execution | 0.880 seconds |
| Slowest execution | 3.031 seconds |
| Projected daily trigger runtime | 36.6 minutes |

These measurements represent limited prototype testing rather than sustained load testing.

### v0.6.0-beta Android Regression Testing

The final targeted Android regression test completed 13 out of 13 verification cases.

| Test Case | Result |
|---|---|
| Redesigned idle interface | Passed |
| SOS drag interaction | Passed |
| Emergency Hotlines dialog | Passed |
| Reporter Profile access | Passed |
| Medical incident detection | Passed |
| Fire & Rescue incident detection | Passed |
| Security incident detection | Passed |
| Voice recording | Passed |
| Emergency report submission | Passed |
| Incident escalation with voice | Passed |
| Reporter Profile statistics update | Passed |
| Emergency hotline dialer integration | Passed |
| Rescue Beacon activation and deactivation | Passed |

### Release APK Validation

- Android changes committed to Git.
- Android changes pushed to GitHub.
- Release APK successfully generated.
- Release APK installation and launch verified.
- Authentication and persistent login verified.
- Emergency report submission verified.
- Dispatcher updates and push notification functionality verified during release smoke testing.

The Android application is prepared for academic presentation and controlled demonstration.

### Further Testing Requirements

- Sustained backend load testing.
- Broader Android device compatibility.
- Extended network reliability testing.
- Concurrent emergency reporting across larger user populations.
- Long-term restriction and synchronization reliability.
- Additional notification failure and retry scenarios.
- Actual backend resource consumption monitoring.
- Comprehensive production security assessment.
- Real-world campus emergency response evaluation.

## Version History

### v0.6.0-beta — Incident Escalation and Emergency Accessibility Update

- Introduced the Incident Escalation System.
- Added existing incident detection.
- Added High, Urgent, and Critical escalation priorities.
- Added optional escalation voice recordings.
- Implemented independent escalation rate limiting.
- Added persistent escalation history.
- Added dispatcher acknowledgment tracking.
- Introduced transaction-based escalation submission.
- Strengthened escalation ownership and eligibility validation.
- Preserved escalation access during RCMS reporting restrictions.
- Improved RCMS restriction and suspension management.
- Redesigned the main SOS interface.
- Introduced minimalist emergency category indicators.
- Repositioned supplementary controls for easier accessibility.
- Added Emergency Hotlines.
- Integrated the native Android phone dialer.
- Updated Reporter Profile reporting statistics.
- Removed unnecessary disciplinary classifications from the user-facing interface.
- Improved submission feedback and duplicate submission protection.
- Improved notification visibility.
- Completed isolated Firestore security rule testing.
- Completed 13 targeted Android regression checks.
- Successfully generated and smoke-tested the release APK.

### v0.5.0-beta — Reporter Conduct Management Update

- Introduced the Reporter Conduct Management System.
- Implemented progressive reporting restrictions.
- Added restricted emergency reporting interface states.
- Implemented authoritative reporting eligibility validation.
- Introduced persistent account-specific restriction management.
- Added automatic reporting access restoration.
- Introduced permanent aggregate reporting statistics.
- Strengthened Firestore reporting integrity rules.
- Preserved Rescue Beacon and notification functionality during reporting restrictions.
- Optimized trusted-time synchronization.
- Reduced unnecessary database requests.
- Optimized binary audio indexing.
- Completed RCMS functional integration and targeted optimization testing.

### v0.4.0-beta — Automated Emergency Notifications Update

- Introduced automatic Report Received notifications.
- Introduced automatic Response Units Dispatched notifications.
- Introduced automatic Incident Resolved notifications.
- Added immediate notification processing.
- Implemented atomic incident status transitions.
- Introduced independent notification processing states.
- Added scheduled fallback processing.
- Implemented bounded automatic retries.
- Added duplicate notification processing protection.
- Introduced stale notification suppression.
- Consolidated scheduled notification queries.
- Reduced scheduled Firestore query requests by approximately 66.7%.

### v0.3.0-beta — Dispatcher Communication Update

- Integrated Firebase Cloud Messaging.
- Introduced dispatcher-to-reporter push notifications.
- Added a dedicated notification management interface.
- Implemented incident-specific notification targeting.
- Introduced student, faculty, and general notification broadcasts.
- Added predefined emergency response notification templates.
- Implemented customizable notification messages.
- Integrated Firebase Installation ID storage.
- Developed a Google Apps Script notification backend.
- Integrated the Firebase Cloud Messaging HTTP v1 API.
- Implemented server-side dispatcher authorization.

### v0.2.0-beta — Rescue Beacon Update

- Introduced the offline Rescue Beacon.
- Added three-second hold activation and deactivation gestures.
- Implemented background distress audio playback.
- Introduced alternating ringing and silence intervals.
- Added inward and outward wave animations.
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
- Initial Android application runtime testing.

## Privacy and Data Handling

SAFEsaSTI processes identification details, authentication information, emergency report details, voice recordings, incident escalation records, Firebase Installation IDs, and reporting activity information to support its intended functionality.

Firebase Installation IDs are associated with emergency reports to enable targeted notifications.

Emergency reports and escalation records are subject to account ownership validation and authorized dispatcher access.

Escalation acknowledgment records are maintained to support incident coordination and accountability.

Notification processing outcomes and attempt counters are stored to support notification recovery, duplicate prevention, and backend monitoring.

The Reporter Conduct Management System maintains account-associated reporting activity records to support reporting integrity and abuse prevention.

Account-specific restriction information is cached locally to improve application responsiveness.

Firestore security rules restrict unauthorized access to sensitive information and protect backend-managed records from unauthorized modification.

Reporting activity statistics do not independently constitute evidence of misconduct or false emergency reporting.

Role-based broadcast notifications must not contain confidential incident details or sensitive personal information.

The Rescue Beacon operates locally and does not independently transmit personal information, location data, or emergency reports.

Emergency hotline integration delegates call handling to the device's native phone interface.

Testers should avoid submitting sensitive personal information or recordings involving actual emergencies during beta testing.

## Known Limitations

- Emergency reporting, incident escalation, and push notifications require an active internet connection.
- Notification delivery may be affected by network availability, device permissions, battery optimization, and operating system restrictions.
- Successful notification submission does not guarantee immediate delivery or acknowledgment.
- Exactly-once notification delivery and delivery order cannot be guaranteed.
- Scheduled notification recovery is subject to Google Apps Script and Firebase service quotas.
- Automatic retries are limited to eligible failures and predefined retry attempts.
- Broader device and operating system compatibility testing remains necessary.
- Role-based notification topics are intended for non-confidential announcements.
- Rescue Beacon effectiveness depends on device hardware and environmental conditions.
- Emergency reporting access may remain unavailable while authoritative eligibility verification is pending.
- Reporting restrictions may affect legitimate emergency reporting, requiring alternative emergency communication channels.
- Emergency hotline calls depend on telecommunications availability and the accuracy of maintained contact information.
- Escalation acknowledgment does not guarantee responder arrival or immediate intervention.
- Backend performance measurements are based on limited prototype testing.
- Database optimization estimates do not constitute independently measured billing results.
- Additional production-scale security, reliability, and performance testing remains necessary.
- SAFEsaSTI is an academic prototype and is not deployed as an official campus emergency response system.

## Disclaimer

SAFEsaSTI is currently an academic project under development.

The downloadable beta is intended for demonstration and testing purposes only. Emergency reports submitted through this version do not dispatch actual emergency responders.

Push notifications, response updates, and campus safety advisories distributed through the beta are intended for demonstration and testing purposes and should not be interpreted as official emergency instructions.

The Incident Escalation System is designed to communicate changes in existing emergency conditions. Escalation submission or acknowledgment does not guarantee emergency intervention.

The Reporter Conduct Management System is designed to promote responsible reporting and discourage system abuse. It does not independently determine whether an emergency is genuine or whether a user has committed misconduct.

The Rescue Beacon is a supplementary audible distress signaling feature. Its effectiveness depends on device hardware, battery availability, speaker volume, surrounding noise, and environmental conditions.

Avoid activating the Rescue Beacon near another person's ears or in situations where its use may cause unnecessary alarm.

Emergency hotline integration opens the device's native phone dialer. Users are responsible for initiating calls appropriately.

Do not place actual emergency hotline calls solely for demonstration or testing purposes.

In an actual emergency, contact authorized campus personnel or official emergency services through established communication channels.

SAFEsaSTI is not a replacement for official emergency services or established campus emergency procedures.

## Feedback

Feedback, bug reports, and suggestions are welcome.

Please use the GitHub Issues section to report problems or recommend improvements.

Do not include personal identification details, OTP codes, authentication tokens, Firebase Installation IDs, or sensitive emergency recordings in public issues.

---

**SAFEsaSTI — Simplifying emergency reporting for a safer campus.**
