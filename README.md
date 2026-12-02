# SAFEsaSTI

**A faster and simpler way to report campus emergencies, receive response updates, and signal for help.**

![Platform](https://img.shields.io/badge/Platform-Android-green)
![Language](https://img.shields.io/badge/Language-Java-orange)
![Backend](https://img.shields.io/badge/Backend-Firebase-yellow)
![Messaging](https://img.shields.io/badge/Messaging-Firebase%20Cloud%20Messaging-orange)
![Status](https://img.shields.io/badge/Status-Beta-blue)
![Version](https://img.shields.io/badge/Version-0.3.0--beta-blue)

## About the Project

SAFEsaSTI is an Android-based campus emergency reporting application designed for the students and faculty of STI College Ortigas-Cainta.

The application aims to simplify emergency reporting through an intuitive, gesture-based interface and voice recording system, reducing the need to type lengthy descriptions during critical situations.

SAFEsaSTI integrates Firebase Cloud Messaging (FCM), enabling authorized campus dispatchers to communicate directly with reporters, provide emergency response updates, and distribute campus-wide safety advisories through push notifications.

SAFEsaSTI also features an offline Rescue Beacon designed to help individuals signal their presence to nearby rescuers when conventional communication methods are unavailable.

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

**Note:** The Rescue Beacon generates a local audible distress signal. It does not automatically submit an emergency report or notify dispatchers.

### Voice-Based Reporting

- Up to 15 seconds of voice recording.
- Real-time audio waveform visualization.
- Recording duration indicator.
- Manual and automatic report submission.
- Category-specific reporting interface.
- Submission retry without requiring another recording.

### Push Notifications and Dispatcher Communication

Firebase Cloud Messaging enables authorized campus dispatchers to send emergency response updates and safety announcements directly to registered SAFEsaSTI users.

- Incident-specific push notifications directed to individual reporters.
- Role-based broadcast notifications for students and faculty.
- General announcements for all subscribed users.
- Custom notification titles and messages.
- Predefined emergency response notification templates.
- Automatic Firebase Cloud Messaging registration.
- Role-based notification topic subscription management.
- Firebase Installation ID-based reporter targeting.
- Background notification delivery.
- Authenticated dispatcher notification requests.
- Server-side notification validation and request cooldown.

#### Notification Recipients

| Recipient | Purpose |
|---|---|
| Specific Reporter | Send updates to the device associated with a particular emergency report. |
| All Students | Distribute announcements to subscribed student devices. |
| All Faculty | Distribute announcements to subscribed faculty devices. |
| All Users | Broadcast general campus safety announcements to subscribed devices. |

#### Predefined Notification Templates

- **Report Acknowledged** — Inform the reporter that their emergency report has been acknowledged.
- **Response Units Dispatched** — Notify the reporter that response units have been dispatched.
- **Response Units Nearby** — Inform the reporter that response units are approaching their location.
- **Response Units Arrived** — Notify the reporter that response units have arrived.
- **Incident Resolved** — Inform the reporter that the reported incident has been marked as resolved.
- **Campus Emergency Advisory** — Distribute important campus safety announcements.
- **All Clear** — Inform users that an emergency situation has been cleared.

Dispatchers can also compose custom notifications based on the circumstances of an incident.

**Note:** Push notifications require an internet connection, appropriate device permissions, and successful FCM registration. Notification submission does not guarantee immediate delivery or confirmation that the recipient has read the message.

### Account Verification

- Student and faculty identification verification.
- School email-based OTP authentication.
- Persistent authenticated sessions.
- OTP expiration, resend cooldown, and request limits.
- Automatic role-based notification subscription management.

### Dispatcher Web Portal

A dedicated web-based interface for authorized campus dispatchers to manage emergency reports and coordinate response activities.

- Emergency report monitoring.
- Incident history and status management.
- Emergency voice recording playback.
- Response unit assignment.
- Incident location and description management.
- Incident resolution.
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
- Atomic submission of emergency reports and audio recordings.
- Firebase Installation ID association with emergency reports.
- Firestore security rules and data validation.
- Duplicate submission prevention.
- Server-side dispatcher authorization for notification requests.
- Notification request cooldown and input validation.

## System Architecture

SAFEsaSTI consists of three primary components:

| Component | Responsibility |
|---|---|
| Android Reporter Application | Emergency reporting, voice recording, Rescue Beacon, and notification reception. |
| Dispatcher Web Portal | Incident monitoring, response coordination, and notification management. |
| Backend Services | Authentication, database management, OTP verification, and push notification delivery. |

### Emergency Reporting Workflow

1. A verified user selects an emergency category.
2. The user records a voice message describing the emergency.
3. The emergency report and audio recording are submitted to Cloud Firestore.
4. The dispatcher receives and reviews the emergency report through the web portal.
5. The dispatcher assigns response units and updates the incident status.
6. The dispatcher can send push notifications to inform the reporter about response progress.
7. The incident is marked as resolved once the appropriate response process has been completed.

### Push Notification Workflow

1. The Android application registers with Firebase Cloud Messaging.
2. The application manages notification topic subscriptions based on the verified user's role.
3. Emergency reports include the reporter's Firebase Installation ID when available.
4. An authenticated dispatcher selects a notification recipient and composes a message.
5. The dispatcher web portal submits the notification request to the Google Apps Script backend.
6. The backend verifies the dispatcher's identity and authorization.
7. The backend submits the notification through the Firebase Cloud Messaging HTTP v1 API.
8. Firebase Cloud Messaging attempts delivery to the targeted device or subscribed notification topic.

## Download and Installation

**Current version: v0.3.0-beta**

[Download SAFEsaSTI APK](../../releases/latest)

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
| HTML | Dispatcher web portal structure |
| CSS | Dispatcher web portal styling |
| JavaScript | Dispatcher web portal functionality |
| Firebase Authentication | User and dispatcher authentication |
| Cloud Firestore | Report, audio, and account data storage |
| Firebase Cloud Messaging | Push notification delivery |
| Firebase Installations | Installation-based notification targeting |
| Google Apps Script | OTP verification and notification backend |
| FCM HTTP v1 API | Server-side notification submission |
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

### Firebase Cloud Messaging Integration Testing

The notification system has undergone initial integration testing covering:

- Firebase Cloud Messaging registration on a physical Android device.
- Firebase Installation ID retrieval and storage.
- Emergency report association with Firebase Installation IDs.
- Student notification topic subscriptions.
- Google Apps Script integration with the FCM HTTP v1 API.
- Backend notification submission.
- Dispatcher authentication and authorization during notification submission.
- End-to-end notification submission from the dispatcher web portal.
- Successful push notification reception on an Android device.
- Student broadcast notification delivery.

Additional testing is required to evaluate foreground notification presentation, faculty and general broadcast delivery, device compatibility, and notification behavior under varying network conditions.

These results demonstrate successful functional and integration testing under the tested conditions. Compatibility across different Android devices and real-world emergency response effectiveness require further evaluation.

## Version History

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

SAFEsaSTI processes identification details, authentication information, emergency report details, voice recordings, and Firebase Installation IDs to support its intended functionality.

Firebase Installation IDs are associated with emergency reports to enable targeted notifications to the reporting device.

Notification requests are processed through a backend service that verifies dispatcher identity and authorization before submitting messages to Firebase Cloud Messaging.

Role-based broadcast notifications are intended for general campus safety announcements and must not contain confidential incident details or sensitive personal information.

The Rescue Beacon operates locally on the device and does not independently transmit personal information, location data, or emergency reports.

Testers should avoid submitting sensitive personal information or recordings involving actual emergencies during beta testing.

## Known Limitations

- Emergency reporting and push notification delivery require an active internet connection.
- Notification delivery may be affected by device permissions, network availability, battery optimization, and operating system restrictions.
- Successful notification submission does not guarantee delivery or recipient acknowledgment.
- Foreground notification presentation requires further development and testing.
- Notification history is not yet persistently stored.
- Role-based notification topics are intended for non-confidential announcements and are not an independent access-control mechanism.
- Rescue Beacon effectiveness depends on device hardware and environmental conditions.
- The application remains an academic prototype and is not deployed as an official campus emergency response system.

## Disclaimer

SAFEsaSTI is currently an academic project under development.

The downloadable beta is intended for demonstration and testing purposes only. Emergency reports submitted through this version do not dispatch actual emergency responders.

Push notifications, response updates, and campus safety advisories distributed through the beta are intended for demonstration and testing purposes and should not be interpreted as official emergency instructions.

The Rescue Beacon is a supplementary audible distress signaling feature. Its effectiveness depends on device hardware, battery availability, speaker volume, surrounding noise, and environmental conditions.

Avoid activating the Rescue Beacon near another person's ears or in situations where its use may cause unnecessary alarm.

This application is not a replacement for official emergency services or established campus emergency procedures.

## Feedback

Feedback, bug reports, and suggestions are welcome.

Please use the GitHub Issues section to report problems or recommend improvements. Do not include personal identification details, OTP codes, authentication tokens, Firebase Installation IDs, or sensitive recordings in public issues.

---

**SAFEsaSTI — Simplifying emergency reporting for a safer campus.**
