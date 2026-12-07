# Bedside Android App

Open the `android` folder in Android Studio, then run Gradle sync and build the app.

On first launch:

1. Allow notification permission.
2. Open Notification Access and enable `Bedside Notification Listener`.
3. Keep Anghami notifications enabled.
4. Play a song in Anghami.

The app reads:

- Anghami notification title/text for the track and artist.
- New WhatsApp, Telegram, SMS, Facebook Messenger notifications for the message card.

The app forces landscape, keeps the screen on, and hides Android navigation/system bars.

## Build the APK online

Push this repository to GitHub. Open the repository on GitHub, select **Actions**, then select **Build Bedside APK**.

Use **Run workflow** for the first build. After it succeeds, open the completed run and download **Bedside-debug-apk**. The downloaded ZIP contains `app-debug.apk`.
