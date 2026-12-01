# SAFEsaSTI

**A faster and simpler way to report campus emergencies and signal for help.**

![Platform](https://img.shields.io/badge/Platform-Android-green)
![Language](https://img.shields.io/badge/Language-Java-orange)
![Backend](https://img.shields.io/badge/Backend-Firebase-yellow)
![Status](https://img.shields.io/badge/Status-Beta-blue)
![Version](https://img.shields.io/badge/Version-0.2.0--beta-blue)

## About the Project

SAFEsaSTI is an Android-based campus emergency reporting application designed for the students and faculty of STI College Ortigas-Cainta.

The application aims to simplify emergency reporting through an intuitive, gesture-based interface and voice recording system, reducing the need to type lengthy descriptions during critical situations.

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

### Account Verification

- Student and faculty identification verification.
- School email-based OTP authentication.
- Persistent authenticated sessions.
- OTP expiration, resend cooldown, and request limits.

### Backend and Data Management

- Firebase Authentication.
- Cloud Firestore database.
- M4A audio recording and binary storage.
- Atomic submission of emergency reports and audio recordings.
- Firestore security rules and data validation.
- Duplicate submission prevention.

## Download and Installation

**Current version: v0.2.0-beta**

[Download SAFEsaSTI APK](../../releases/latest)

### System Requirements

- Android 7.0 or later.
- Active internet connection for account verification and emergency report submission.
- Microphone access for voice-based reporting.
- Functional device speaker for Rescue Beacon playback.
- Registered student or faculty identification number and school email address.
- Optional notification access for Rescue Beacon notification controls on Android 13 and later.

The Rescue Beacon does not require an active internet connection once initial account verification has been completed.

### Installation Guide

1. Download the APK from the Releases section.
2. Open the downloaded APK file.
3. Allow installation from the selected source if prompted.
4. Install and launch SAFEsaSTI.
5. Complete account verification.
6. Grant the necessary application permissions.
7. Explore the emergency reporting interface and Rescue Beacon functionality.

## Technology Stack

| Technology | Purpose |
|---|---|
| Java | Application development |
| XML | Android user interface |
| Android SDK | Native Android functionality |
| Android Studio | Development environment |
| Android Foreground Services | Background Rescue Beacon playback |
| Android MediaPlayer | Distress audio playback |
| Android Canvas and ValueAnimator | Custom wave animations |
| Firebase Authentication | User authentication |
| Cloud Firestore | Report and audio storage |
| Google Apps Script | OTP verification backend |
| OkHttp | API communication |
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

These results demonstrate successful functional testing under the tested conditions. Compatibility across different Android devices and real-world rescue effectiveness require further evaluation.

## Version History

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

SAFEsaSTI processes identification details, authentication information, emergency report details, and voice recordings to support its intended functionality.

The Rescue Beacon operates locally on the device and does not independently transmit personal information, location data, or emergency reports.

Testers should avoid submitting sensitive personal information or recordings involving actual emergencies during beta testing.

## Disclaimer

SAFEsaSTI is currently an academic project under development.

The downloadable beta is intended for demonstration and testing purposes only. Emergency reports submitted through this version do not dispatch actual emergency responders.

The Rescue Beacon is a supplementary audible distress signaling feature. Its effectiveness depends on device hardware, battery availability, speaker volume, surrounding noise, and environmental conditions.

Avoid activating the Rescue Beacon near another person's ears or in situations where its use may cause unnecessary alarm.

This application is not a replacement for official emergency services or established campus emergency procedures.

## Feedback

Feedback, bug reports, and suggestions are welcome.

Please use the GitHub Issues section to report problems or recommend improvements. Do not include personal identification details, OTP codes, or sensitive recordings in public issues.

---

**SAFEsaSTI — Simplifying emergency reporting for a safer campus.**
