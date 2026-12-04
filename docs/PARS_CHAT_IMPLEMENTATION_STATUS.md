# PARS CHAT 1.0 — Implementation Status

Last updated: 2026-12-04

## Implemented in repository source

1. **Registration and login:** Firebase email/password authentication, validation, loading/error states, profile document creation, session restoration and sign-out.
2. **User profiles:** display-name editing, profile-photo upload to Firebase Storage, and photo rendering in profile, directory and conversation list.
3. **User search:** live Firestore user directory, display-name search, current-user exclusion and blocked-user filtering.
4. **Private chat:** deterministic two-user conversation IDs, realtime Firestore message timeline and text sending.
5. **Online/offline:** app foreground/background presence updates. Presence is stored separately from public profile fields.
6. **Last seen:** timestamp updates when the app leaves foreground. Users can hide online and last-seen independently; Firestore rules enforce those read preferences. Lifecycle presence can still become stale after abrupt process termination.
7. **Read receipts:** per-message readBy map, read marking on open, sender-side read status, and rules that prevent users forging another member's receipt.
8. **Edit/delete:** sender-authorized message edit and soft-delete.
9. **Reply/forward:** reply metadata and forward source-message metadata; forwarding currently supports text messages.
10. **Images:** system image picker, Firebase Storage upload, and in-chat image rendering.
11. **Voice messages:** in-app microphone recording, audio upload, audio-file attachment and playback.
12. **Groups:** create groups, group admin role, rename groups, add/remove members, and group chat.
13. **Notifications:** FCM token registration/removal, Android notification service/channel, and Cloud Function message trigger with block/suspension checks.
14. **Block users:** block/unblock screen, directory and home filtering, private-message and media-upload enforcement, and push-notification suppression for blocked private chats.
15. **Admin panel:** custom-claim gate, user/conversation counts, admin-only account listing, suspend/enable callable, audit records, and server-only suspension enforcement in Firestore/Storage.

## Latest interface and branding pass (2026-11-16)\n\n- Added the Faravahar + speech-bubble brand mark to the welcome, authentication, home, profile/settings, user directory, group creation/management, blocked-user and admin headers.\n- Applied a global Persian right-to-left layout direction at the app root.\n- Launcher icon and app label use the PARS CHAT identity.\n- Static source checks confirmed balanced braces and expected brand imports after the RTL change. A later GitHub Actions run (run #19, 2026-11-16) completed successfully and produced the `PARS-CHAT-debug-apk` artifact. This confirms that the debug APK build completed for that commit; it does not replace installation and runtime QA on a physical device.\n\n## Firebase source/configuration included

- `firestore.rules`: membership, private-chat block checks, group roles, message ownership, read-receipt integrity, per-field presence privacy, device tokens, custom admin claims and suspended-account checks.
- `storage.rules`: participant-only image/audio uploads, profile-photo access, size and MIME checks, private-chat block checks, and suspended-account checks.
- `functions/index.js`: FCM notifications, admin-only account status listing and suspension.
- `functions/set-admin.js`: trusted local script to grant the initial admin custom claim.
- `firebase.json` and `.firebaserc`: deployment configuration for project `parschat-3f91f`.
- `docs/FIREBASE_DEPLOYMENT.md`: deployment and first-admin setup.

## Still required before production use

- [ ] Deploy Firestore rules, Storage rules and Cloud Functions to the existing Firebase project.
- [ ] Confirm Firebase Storage and Cloud Functions are enabled for the project.
- [ ] Provision the intended administrator UID using the trusted Admin SDK script.
- [ ] Test registration, two-account private chat, groups, block enforcement, media upload, FCM delivery and admin suspension against the real Firebase project.
- [ ] Run Firebase Emulator/security-rule tests and fix any denied/over-permissive cases.
- [x] Compile the Android app through GitHub Actions and produce a debug APK artifact (run #19, 2026-11-16).
- [ ] Install the APK on a real device and complete UI/device QA.
- [ ] Verify lifecycle presence behavior under force-stop, connectivity loss and process death; a Realtime Database onDisconnect backend may be needed for stronger presence guarantees.
- [ ] Add pagination and operational monitoring before scaling beyond a small initial user base.

## Build policy

The GitHub Actions APK workflow is configured for manual dispatch only. Run #19 completed successfully on 2026-11-16 and produced the `PARS-CHAT-debug-apk` artifact. The artifact confirms build success for that commit only; later source changes require a fresh build, and the app still needs real-device testing before it can be described as working.
