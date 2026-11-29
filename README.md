# SAFEsaSTI

**A faster and simpler way to report campus emergencies.**

![Platform](https://img.shields.io/badge/Platform-Android-green)
![Language](https://img.shields.io/badge/Language-Java-orange)
![Backend](https://img.shields.io/badge/Backend-Firebase-yellow)
![Status](https://img.shields.io/badge/Status-Beta-blue)

## About the Project

SAFEsaSTI is an Android-based campus emergency reporting application designed for the students and faculty of STI College Ortigas-Cainta.

The application aims to simplify emergency reporting through an intuitive, gesture-based interface and voice recording system, reducing the need to type lengthy descriptions during critical situations.

SAFEsaSTI is developed as an academic project with the goal of improving campus safety, emergency communication, and response coordination.

## Key Features

### Gesture-Based Emergency Reporting

Quickly select an emergency category by dragging the SOS button in the corresponding direction:

- 🟡 **Medical** — Swipe left.
- 🟢 **Fire & Rescue** — Swipe up.
- 🔵 **Security** — Swipe right.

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

**Current version: v0.1.0-beta**

[Download SAFEsaSTI APK](../../releases/latest)

### System Requirements

- Android 7.0 or later.
- Active internet connection.
- Microphone access.
- Registered student or faculty identification number and school email address.

### Installation Guide

1. Download the APK from the Releases section.
2. Open the downloaded APK file.
3. Allow installation from the selected source if prompted.
4. Install and launch SAFEsaSTI.
5. Complete account verification.
6. Explore the emergency reporting interface.

## Technology Stack

| Technology | Purpose |
|---|---|
| Java | Application development |
| XML | Android user interface |
| Android SDK | Native Android functionality |
| Android Studio | Development environment |
| Firebase Authentication | User authentication |
| Cloud Firestore | Report and audio storage |
| Google Apps Script | OTP verification backend |
| OkHttp | API communication |
| Git and GitHub | Version control |

## Development Status

- [x] Student and faculty onboarding
- [x] Email OTP verification
- [x] Session management
- [x] Gesture-based emergency selection
- [x] Voice recording and visualization
- [x] Emergency report submission
- [x] Audio storage integration
- [x] Submission failure recovery
- [x] Firestore security rules
- [x] Reporter application runtime testing
- [ ] Dispatcher dashboard integration
- [ ] Administrator dashboard integration
- [ ] Full system integration testing
- [ ] Production deployment

## Testing and Reliability

The reporter application has undergone functional testing covering authentication, emergency selection, recording, submission, audio integrity, and failure recovery.

The redesigned emergency reporting workflow passed 40 runtime checks, including simulated submission failure and retry scenarios.

## Privacy and Data Handling

SAFEsaSTI processes identification details, authentication information, emergency report details, and voice recordings to support its intended functionality.

Testers should avoid submitting sensitive personal information or recordings involving actual emergencies during beta testing.

## Disclaimer

SAFEsaSTI is currently an academic project under development.

The downloadable beta is intended for demonstration and testing purposes only. Emergency reports submitted through this version do not dispatch actual emergency responders.

This application is not a replacement for official emergency services or established campus emergency procedures.

## Feedback

Feedback, bug reports, and suggestions are welcome.

Please use the GitHub Issues section to report problems or recommend improvements. Do not include personal identification details, OTP codes, or sensitive recordings in public issues.

---

**SAFEsaSTI — Simplifying emergency reporting for a safer campus.**
