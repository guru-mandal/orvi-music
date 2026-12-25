# Contributing to Orvi

Thank you for helping improve **Orvi**! Open-source contributions of bug fixes, UI refinements, audio DSP enhancements, and lyrics/metadata improvements are warmly welcomed.

## Development Setup

1. Fork & clone the repository:
   ```bash
   git clone https://github.com/guru-mandal/orvi-music.git
   cd orvi-music
   ```
2. Copy `local.properties.template` to `local.properties` and set your `sdk.dir` path.
3. Open in **Android Studio** (or build via Gradle):
   ```bash
   ./gradlew :app:assembleDebug
   ./gradlew :app:testDebugUnitTest
   ```

## Guidelines

- **Never commit secrets or local configs**: Do not commit `local.properties`, `*.jks`, `*.keystore`, `google-services.json`, or `*.apk` artifacts.
- **Keep architecture clean**: UI/Theme customizations live in `theme/` and `music/MusicThemeManager.kt`, streaming resolvers in `music/`, and shared HTTP clients in `utils/NetClient.kt`.
- **Test before submitting**: Verify `:app:assembleDebug` and unit tests pass, and include screenshots when changing UI layouts.
