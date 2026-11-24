# Contributing to Melos

Thank you for your interest in contributing to Melos! We welcome contributions that help improve sound quality, performance, UI/UX refinement, and lawful catalog support.

## Guidelines

1. **Lawful Sources Only:** Never contribute code designed to bypass DRM, rip streams, scrape private APIs, or extract audio from prohibited services.
2. **Architecture Compliance:** Follow Clean Architecture:
   - Domain layer remains free of Android dependencies.
   - UI components use Jetpack Compose with Material 3 and Helvetica typography tokens.
   - Database entities are mapped through domain models.
3. **Audio Integrity:** Always test audio changes on physical devices with both speakers and wired/Bluetooth audio routes.
4. **Code Quality:** Ensure all unit tests pass before opening a pull request:
   ```bash
   ./gradlew testDebugUnitTest
   ```

## Pull Request Workflow

1. Fork the repository and create your branch from `main`:
   ```bash
   git checkout -b feature/your-feature-name
   ```
2. Commit your changes using Conventional Commits format (`feat:`, `fix:`, `docs:`, `refactor:`, `test:`).
3. Push to your fork and submit a Pull Request describing your changes, test results, and device compatibility.
