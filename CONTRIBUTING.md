<p align="left">
  <img src="docs/branding/melos-icon.png" alt="Melos Purple Wave" width="48" align="absmiddle" />
  <strong>&nbsp; Contributing to Melos</strong>
</p>

# Contributing to Melos

Thank you for your interest in contributing to Melos! We welcome contributions that help improve sound quality, performance, UI/UX refinement, accessibility, and lawful catalog support.

## Guidelines

1. **Lawful Sources Only:** Never contribute code designed to bypass DRM, rip streams, scrape private APIs, or extract audio from prohibited services.
2. **Architecture & Design System Compliance:** Follow Clean Architecture:
   - Domain layer remains free of Android dependencies.
   - UI components use Jetpack Compose with Material 3 tokens (`MaterialTheme.colorScheme.primary` for Dark OLED Purple Wave `#AC71FB` / Light Purple Wave `#6422D8`), `MelosTypography`, accessible `semantics` (`Role`, `contentDescription`, `48dp` minimum targets), and string resources.
   - Database entities are mapped through domain models.
3. **Audio & Device Integrity:** Always test audio changes on physical devices with speakers, wired/Bluetooth audio routes, and `MediaSession` background controls.
4. **Code Quality & Verification:** Ensure unit tests, Android Lint, R8 release builds, and Compose UI checks pass before opening a pull request:
   ```powershell
   .\gradlew.bat testDebugUnitTest lintDebug assembleRelease --console=plain
   .\gradlew.bat connectedDebugAndroidTest --console=plain
   ```

## Pull Request Workflow

1. Fork the repository and create your branch from `master`:
   ```bash
   git checkout -b feature/your-feature-name
   ```
2. Commit your changes using Conventional Commits format (`feat:`, `fix:`, `docs:`, `refactor:`, `test:`).
3. Push to your fork and submit a Pull Request describing your changes, test results, and device compatibility.
