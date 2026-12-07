# Bedside Android App

Open the `android` folder in Android Studio, then run Gradle sync and build the app.

On first launch:

1. Allow notification permission.
2. Open Notification Access and enable `Bedside Notification Listener`.
3. Set Bedside as the default phone app to show cellular calls in the app and answer or reject them.
4. Keep Anghami notifications enabled.
5. Play a song in Anghami.

The app reads:

- Anghami media-session metadata for the track, artist, cover art, duration, and playback state.
- Play/pause and previous/next actions through Anghami's active media session.
- Individual WhatsApp, Telegram, Outlook, SMS, and Facebook Messenger notifications, with sender and message details when provided by the notification.

The app shows a centered bedside clock, music card, and temporary message card. Group-summary notifications are ignored so the message card can show individual messages instead of a combined count. It forces landscape, keeps the screen on, and hides Android navigation/system bars.

When Bedside is the default phone app, incoming cellular calls appear in an in-app call screen with answer and reject controls. Calls received while Bedside is in the background open the same screen from a full-screen call notification. The app also provides a basic dial pad as required by Android's default phone app role.

## Build the APK online

Push this repository to GitHub. Open the repository on GitHub, select **Actions**, then select **Build Bedside APK**.

Use **Run workflow** for the first build. After it succeeds, open the completed run and download **Bedside-debug-apk**. The downloaded ZIP contains `app-debug.apk`.
