BUILD THE APK
1. Install Android Studio, then File > Open this folder and let Gradle sync.
2. Build > Build APK(s). Output: app/build/outputs/apk/debug/app-debug.apk
   (or run ./gradlew assembleDebug after Studio generates the wrapper)

BEFORE FIRST RUN
- Luma API key: lumalabs.ai (Dream Machine API)
- TikTok: create an app at developers.tiktok.com, add the "Content Posting API"
  product, scope video.publish, and register redirect URI: dailyvideo://auth
  (if TikTok rejects a custom scheme, use an https redirect page that forwards to dailyvideo://auth)
- Unaudited TikTok apps can only post PRIVATE (SELF_ONLY). Submit for audit to post publicly,
  then change privacy_level in TikTok.kt.
