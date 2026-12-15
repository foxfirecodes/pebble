# Pebble

A local media compressor for Android 10 and later. Use JDK 17 or 21 and the Android SDK with platform 35 and Build Tools 35.0.0.

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
```

The debug APK is in `app/build/outputs/apk/debug/`. Exports go to Downloads/Pebble. Keep Pebble open while exporting. The app writes a temporary encoded file before publishing the copy, so it may need twice the output size in free storage.

## Behavior

- Video uses H.264 in MP4 with AAC when sound is present. Audio uses AAC in M4A. Media3 selects Android codecs and can use hardware acceleration. Device codec support varies.
- Preview and export use the same settings. Only the preview has a time range. The first changed interval is selected using up to 36 frames starting at 0 seconds, every 5 seconds. If none qualifies, the preview starts at 0.
- Still images use JPEG with a white background for transparency. Animated images are unsupported. A 16 megapixel cap limits memory use.
- Tildes indicate bitrate-based estimates. Encoders can overshoot targets and already compressed originals can be smaller than the output.

The tests cover motion thresholds, scan limits, scrub ranges, bitrate estimates, screen transitions, clipping configuration and JPEG creation. Hardware codecs and playback require device testing.
