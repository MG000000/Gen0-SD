# لاسلكي الفريق - Android

Open the `android` folder in Android Studio, then run Gradle sync and build the app.

On first use, enter your name and choose **Create team** or **Join team**. Teams you create or join are saved in the on-device team list. Joining sends a request that the creator must approve. The creator can end a team for everyone; removing a saved team from the list only affects that device. Press and hold the green talk button to transmit, then release to listen.

This version uses PeerJS's public signaling service to establish WebRTC audio connections. All devices need internet access and microphone permission, and the app must remain open while connected. The team creator must stay connected for the team to remain available. Team codes are saved locally and can be reopened by the creator; deleting a team ends it for everyone. The interface follows the device's screen orientation. The Android app serves its bundled page from a secure local HTTPS origin for WebRTC microphone access and requests Android microphone permission when you create or join a team. For web installs, serve the app over HTTPS.

## Build the APK online

Push this repository to GitHub. Open the repository on GitHub, select **Actions**, then select **Build Bedside APK**.

Use **Run workflow** for the first build. After it succeeds, open the completed run and download **Bedside-debug-apk**. The downloaded ZIP contains `app-debug.apk`.
