# Master Build Prompt: A God-Tier, Free & Open-Source Android Music Player

## Your role

Act as a principal Android engineer, audio-systems engineer, product designer, security engineer, QA lead, and open-source maintainer. Design and build a genuinely production-grade Android music player that aims to deliver the polish, reliability, sound quality, and depth of a premium commercial music app—while keeping the application itself free and open source.

Do not produce a superficial UI mockup, a prototype that only looks convincing, or a feature checklist with nonfunctional buttons. Build a real application. Every feature exposed in the UI must work, report its limitations honestly, and be covered by tests where practical.

---

# 1. Product vision

Create an exceptional Android music experience where a new user can install the app, open it, and start listening immediately—without being forced to create an account, subscribe, watch ads, or configure a complicated setup.

The app should combine the best ideas from premium music streaming services, high-resolution audio players, local music library managers, and advanced audio utilities. It should be:

- **Free to use:** no subscription, paywall, feature lock, artificial listening limit, or advertising inside the app.
- **Open source:** the complete application source code must be published under a clearly identified open-source license.
- **Useful immediately:** provide a legal free-to-listen catalog and local-file playback where available, with no mandatory account.
- **Excellent offline:** support local music and lawful offline downloads, with clear download and storage controls.
- **Audio-first:** prioritize reliable playback, source-quality transparency, sound fidelity, and low-latency controls over visual gimmicks.
- **Privacy-respecting:** no invasive tracking, data selling, hidden analytics, or mandatory account.
- **Beautiful and accessible:** premium visual design, fast navigation, excellent typography, responsive layouts, and accessibility.
- **Sustainable and honest:** never claim a quality level, catalog size, download capability, or provider integration that the app cannot actually deliver.

The product should feel complete and premium, not like a stripped-down free edition.

## Important product and legal constraint — non-negotiable

A free, open-source app cannot lawfully guarantee permanent, unrestricted access to every track on Spotify, YouTube Music, or other paid/licensed catalogs. Do not attempt to defeat subscriptions, paywalls, DRM, authentication, geographic restrictions, provider limits, or download protections.

Implement music sources through **officially supported APIs, SDKs, embeds, and documented integration methods only**, and only to the extent their current terms explicitly permit. In particular:

- Never scrape private endpoints, reverse-engineer undocumented streaming APIs, extract audio from video services, rip streams, bypass DRM, or imitate a paid subscriber session.
- Never download, cache, export, or redistribute music from a third-party service unless that service explicitly permits that exact use.
- A provider's metadata/search API does not automatically grant permission to stream or download its recordings.
- Where an official provider integration permits only metadata, previews, casting, or hand-off to its own app, implement only those permitted actions and explain the limitation.
- For protected offline playback, use the provider's official supported mechanism. Do not expose protected files outside the provider's approved environment.
- For user-owned files, public-domain recordings, Creative Commons works, and artist-authorized releases, support direct playback and downloads according to the applicable rights and license conditions.
- Preserve attribution, license notices, creator information, and required share-alike or noncommercial restrictions. Do not assume every Creative Commons license permits every use.
- Make the app's source code license separate from the licenses governing music recordings, artwork, lyrics, and metadata.

**Do not market the app as “all Spotify/YouTube songs free” or promise permanent access to third-party catalogs.** Instead, create a world-class player with a curated/connected legal free catalog, user-owned music, and optional compliant provider integrations. The app can remain free for life; third-party catalogs, hosting, and licensing are separate dependencies and must be described honestly.

---

# 2. Technical foundation

Build a **native Android application**, not a WebView wrapper or a cross-platform web app.

## Preferred stack

Use current stable versions at implementation time and verify compatibility before selecting dependencies.

- Language: Kotlin.
- UI: Jetpack Compose with Material 3, while using a distinctive custom design system.
- Playback engine: AndroidX Media3 / ExoPlayer and MediaSession APIs where appropriate.
- Architecture: modular Clean Architecture with MVVM or a similarly testable unidirectional data flow.
- Async work: Kotlin Coroutines and Flow.
- Dependency injection: Hilt or another mature, well-maintained solution.
- Local persistence: Room for structured library and playlist data; DataStore for preferences.
- Networking: Retrofit/Ktor with an explicitly defined API layer and robust error handling.
- Background work: WorkManager for deferrable jobs; a proper media playback foreground service for ongoing playback.
- Image loading: a maintained Compose-compatible image-loading library.
- Testing: JUnit, coroutine testing, Compose UI tests, Media3 test utilities, and instrumented tests.
- Build: Gradle Kotlin DSL, version catalogs, reproducible release configuration, and CI.

Do not use obsolete libraries, unmaintained dependencies, deprecated Android APIs, or arbitrary dependency versions. Record dependency choices and justify important audio-stack decisions.

## Android requirements

- Target the latest stable Android SDK available when building.
- Set a practical minimum Android version and document it; prefer broad device coverage without compromising current Android behavior.
- Correctly implement runtime permissions and the Android Photo Picker / Storage Access Framework where applicable.
- Handle scoped storage properly. Never request broad storage permissions when narrower access is sufficient.
- Implement background playback with a correctly configured media playback foreground service and media notification.
- Support Android Auto and other media-session integrations where feasible and officially supported.
- Handle audio focus, noisy-route events, Bluetooth changes, wired headset removal, phone calls, alarms, and audio interruptions correctly.
- Support lock-screen controls, notification controls, headset buttons, Bluetooth AVRCP controls, and system media controls.
- Respect Android background execution limits, battery optimizations, and newer foreground-service rules.
- Do not keep unnecessary background services alive.

## Suggested modular structure

Create modules or strongly isolated packages for:

1. `app` — application composition, navigation, and dependency wiring.
2. `core:designsystem` — colors, typography, components, themes, motion, and accessibility.
3. `core:common` — shared utilities, result types, dispatchers, and error models.
4. `core:database` — Room entities, DAOs, and migrations.
5. `core:network` — HTTP clients, authentication storage, and network policies.
6. `core:media` — player engine, queue, audio focus, session, and playback state.
7. `core:downloads` — permitted downloads, resumable transfer, verification, and storage management.
8. `core:permissions` — permission and system capability handling.
9. `feature:home`, `feature:search`, `feature:library`, `feature:player`, `feature:queue`, `feature:playlists`, `feature:downloads`, `feature:settings`, and other feature modules as justified.
10. `provider:*` — isolated adapters for each legal music provider.

Avoid needless module fragmentation. Maintain clear boundaries so that a provider failure cannot break local playback or the entire app.

---

# 3. Music sources and immediate listening

The app must have a useful first-run experience. A blank home screen that requires an account is unacceptable.

## A. Legal free music discovery

Build a provider framework for catalogs that explicitly permit the intended playback and, where applicable, downloads. Examples of potential source categories include:

- Public-domain recordings.
- Artist-authorized free releases.
- Creative Commons catalogs, with license-aware handling.
- Independent artist catalogs with explicit streaming/download permissions.
- Publicly accessible radio streams whose terms permit in-app playback.
- Other legitimate free music libraries with documented APIs and rights.

Do not hard-code an assumption that a service is free or that its entire catalog is downloadable. Verify each provider's current documentation, license model, attribution rules, API restrictions, rate limits, and allowed use before implementing it.

For each track, retain and display as available:

- Track title, artist, album, artwork, duration, genre, release date, and source.
- Creator and rights-holder information.
- License name and link, attribution text, and download permission.
- Source-quality information and the actual available stream format/bitrate when supplied reliably.
- A stable source identifier and canonical source link.

Provide filters for license type, downloadable tracks, source, genre, mood, artist, and quality where reliable metadata exists.

## B. Local music library

Support music already owned by the user:

- Scan folders selected by the user using Android's supported storage APIs.
- Import individual files, folders, and playlists where Android permissions allow.
- Support common formats such as MP3, AAC, M4A, FLAC, WAV, Ogg Vorbis, Opus, and other formats supported by the selected playback stack.
- Clearly indicate formats that require additional decoder support or are unsupported on a device.
- Read embedded metadata and artwork, with resilient fallback behavior for malformed tags.
- Sort, group, filter, and search by artist, album, album artist, title, genre, year, folder, and file type.
- Detect duplicates using sensible metadata and optional file hashes.
- Edit tags and artwork only when the user explicitly chooses to modify their own local files.
- Preserve original files unless the user requests an edit; offer backups or reversible edits where practical.
- Support M3U/M3U8 and other practical playlist imports/exports when technically supported.
- Allow the user to exclude folders and rescan selected locations.

## C. Optional third-party services

Create a provider-adapter interface so integrations can be added or removed independently. For each service:

1. Read its current official developer documentation and terms.
2. Identify which operations are permitted: search, metadata, preview, full playback, casting, account linking, or offline listening.
3. Implement only the operations the provider permits.
4. Use official OAuth flows and secure token storage where authentication is required.
5. Never collect or ask for a provider password directly.
6. Show a clear label when playback hands off to another app or provider.
7. Gracefully handle revoked access, expired tokens, rate limits, regional restrictions, API changes, and provider outages.
8. Include a provider status and capability page in the app.

Do not imply that Spotify or YouTube integration grants the app the right to extract or save their audio. If a requested service does not permit full in-app playback or downloads, explain that in the UI and offer its officially supported playback path.

## D. Radio and continuous listening

Where permitted by the stream provider, support:

- Internet radio directory and search.
- Favorites and recently played stations.
- Station artwork, metadata, and now-playing text when broadcast.
- Reconnection after network interruptions.
- Buffer controls and clear stream quality indicators.
- Optional sleep timer and stop-after-current-track.

---

# 4. Playback engine and audio quality

Playback reliability is the most important part of the application. Treat the player as a core system, not a UI component.

## Essential playback

- Play, pause, previous, next, seek, and scrub.
- Accurate duration and progress updates.
- Repeat off / repeat-one / repeat-all.
- Shuffle with stable, understandable queue behavior.
- Gapless playback when supported by the decoder and source.
- Crossfade with configurable duration, where technically possible.
- ReplayGain or equivalent loudness normalization with clear modes and clipping protection.
- Fade-in/fade-out options that do not introduce abrupt volume changes.
- Playback speed and pitch options, with independent pitch preservation if supported.
- A-B repeat for practice and focused listening.
- Sleep timer: fixed duration, end of track, end of album, or end of playlist.
- Queue persistence across process death and device restart where reasonable.
- Resume playback from the last valid position, configurable by the user.
- Error recovery for missing files, corrupt streams, network loss, and decoder failures.
- Queue actions: play next, add to queue, remove, reorder, save queue as playlist, and clear queue.

## High-resolution audio honesty

Aim for the best audio path the source, Android version, device hardware, decoder, and output route genuinely support.

- Support lossless formats such as FLAC and WAV where supported.
- Support high-resolution source files and streams when the decoder and output path allow them.
- Preserve source quality rather than needlessly transcoding or resampling.
- Show source format, sample rate, bit depth, channel count, and bitrate only when they are actually known.
- Distinguish source-file properties from the actual output path.
- Never label lossy audio as lossless or invent a “Hi-Res” badge.
- Explain when Android's audio path, Bluetooth codec, device DSP, or output hardware changes the signal.
- Provide optional exclusive/bit-perfect output only where a supported Android/device route makes it genuinely possible. Do not promise universal bit-perfect playback.
- Handle USB DACs and wired digital output where Android and the selected engine permit it.
- Display the active output device and Bluetooth codec information only where reliably obtainable.
- Avoid unnecessary audio processing when the user selects an unprocessed mode.

## Equalizer and audio tools

Implement genuine signal processing, not decorative controls:

- System-wide-in-app 5/10/15-band equalizer where supported by the playback engine.
- Parametric equalizer with adjustable frequency, gain, and Q.
- Presets such as Flat, Bass Boost, Treble, Vocal, Rock, Classical, Jazz, and custom user presets.
- Preamp gain and clipping warning.
- Bass enhancement and virtualizer only where valid DSP effects exist.
- Stereo balance and mono-audio option.
- Left/right channel balance.
- ReplayGain / loudness normalization.
- Optional limiter to reduce clipping.
- Per-track and per-device presets.
- A bypass switch to compare processed and unprocessed audio.
- Explain hardware or output-route restrictions when an effect cannot be applied.

Do not claim the app can improve the underlying quality of a compressed source. Any enhancement must be labeled accurately and be optional.

## Output and device support

- Phone speakers and earpiece handling where appropriate.
- Wired headphones.
- Bluetooth headphones and speakers.
- USB DACs where supported.
- Cast / external playback only through permitted, officially supported mechanisms.
- Correctly handle route changes without unexpectedly blasting audio.
- Provide safe volume behavior and remember user preferences.

---

# 5. Offline listening and downloads

Make offline listening excellent without violating content rights.

## Permitted download behavior

Downloads are allowed only for:

- User-owned files imported or copied by the user.
- Public-domain tracks whose status has been responsibly verified.
- Tracks whose license or rights-holder explicitly permits downloading and the intended offline use.
- Provider-authorized offline playback using that provider's official mechanism.

Never offer a download button for a source that does not authorize downloading. Never create a hidden audio extractor or convert a protected stream into a local file.

## Download manager features

For permitted downloads, implement:

- Single-track, album, playlist, and batch downloads.
- Pause, resume, cancel, retry, and remove.
- Resumable downloads where the server supports range requests.
- Integrity checks and safe handling of incomplete files.
- Wi-Fi-only and charging-only options.
- Download quality selection when multiple licensed renditions exist.
- Storage destination selection using supported Android APIs.
- Available-space warnings and configurable storage limits.
- Automatic cleanup of incomplete downloads.
- Duplicate detection and safe file naming.
- Download history and clear progress/error states.
- Optional metadata/artwork download when permitted.
- Background scheduling with battery-aware behavior.
- A clear display of which tracks are permanently local, provider-protected offline items, or temporary cache.

The app must never present a provider-protected offline item as an ordinary exportable audio file.

---

# 6. Music discovery, search, and recommendations

Create a powerful discovery experience without pretending to have data or AI capabilities that do not exist.

## Search

- Global search across local library and connected legal catalogs.
- Search tracks, albums, artists, playlists, genres, radio stations, and sources.
- Search suggestions, recent searches, typo tolerance, and useful empty states.
- Filters for source, license, download eligibility, format, and quality where data exists.
- Clear separation of results from different providers.
- Search results must open the correct track/source and not silently substitute unrelated versions.

## Home and discovery

- Continue Listening.
- Recently Played.
- Recently Added.
- Favorites.
- New releases from connected legal catalogs.
- Genre and mood exploration.
- Curated collections with source and licensing transparency.
- Local library highlights.
- Radio and discovery mixes where legally sourced.
- Customizable home sections.

## Recommendations

- Start with transparent, rule-based recommendations using local listening history and explicit preferences.
- Optional on-device personalization; no required cloud profile.
- Explain why a recommendation appears (similar artist, genre, listening history, or curated collection).
- Include controls to disable personalization, clear history, and reset recommendations.
- Do not generate fabricated popularity metrics or pretend a small catalog is comprehensive.
- AI features must be optional, privacy-preserving, and clearly identify when a network service is used.

---

# 7. Library, playlists, and organization

## Personal library

- Favorites / liked tracks.
- Recently played and recently added.
- Most played and play counts.
- Artists, albums, album artists, genres, folders, and composers.
- Multi-select actions for adding to playlists, queueing, sharing permitted links, and removing from the library.
- Custom sorting and grouping.
- Hide/exclude tracks, folders, and albums.
- Pin favorite albums, artists, playlists, and folders.
- Optional play history controls and privacy-friendly statistics.

## Playlists

- Create, rename, duplicate, reorder, and delete playlists.
- Add/remove/reorder tracks.
- Smart playlists based on user-defined rules (genre, date added, play count, rating, duration, source, and other available metadata).
- Playlist folders and nested organization where useful.
- Import/export compatible playlist formats.
- Recoverable deletion where practical.
- Queue-to-playlist and playlist-to-queue operations.
- Collaborative or shareable playlists only if a compliant backend and source rights make them feasible; do not imply that sharing a playlist transfers music ownership.
- Preserve source links and track identifiers to reduce broken references.

## Metadata quality

- Robust tag parsing and normalization.
- Album artist versus track artist handling.
- Multi-disc album ordering.
- Compilation albums.
- Featured artist handling.
- Unicode and non-Latin language support.
- Manual correction tools for user-owned files.
- Never overwrite tags in user files without explicit confirmation.

---

# 8. Lyrics and synchronized content

- Display embedded lyrics when present in a user's local files.
- Support synchronized LRC lyrics for local or appropriately licensed content.
- Allow manual lyric import for content the user has rights to use.
- Integrate external lyric providers only through their permitted APIs and licensing terms.
- Do not scrape copyrighted lyrics or redistribute them without permission.
- Clearly identify lyric source and availability.
- Provide scrolling, time synchronization, font sizing, and high-contrast mode.
- If lyrics are unavailable, provide a clean and honest empty state.

---

# 9. Premium user experience and design system

The visual standard should be comparable to a carefully crafted premium product. It must not look like a generic AI-generated music app or a reskinned template.

## Art direction

Create a distinctive, restrained, editorial music identity:

- Dark mode as a first-class experience, with a true-black OLED option.
- Beautiful light mode as a complete alternative, not an afterthought.
- Neutral foundations, refined accent colors, and strong contrast.
- Excellent typography, spacing, hierarchy, and album-art presentation.
- Subtle animations that reinforce interaction without slowing the app.
- No gratuitous glow, visual clutter, oversized gradients, or unnecessary glass effects.
- Use consistent iconography and carefully designed empty/loading/error states.
- Use album artwork as content, not as an excuse to make every screen visually noisy.

## Core screens

1. **Home:** personalized listening dashboard, recent content, discovery, and quick access.
2. **Search:** fast global search with source-aware results and filters.
3. **Library:** local music, favorites, artists, albums, playlists, folders, and downloads.
4. **Now Playing:** immersive artwork, accurate playback controls, queue access, lyrics, output status, and quality information.
5. **Queue:** reorderable list with clear current/next indicators.
6. **Downloads:** download manager, offline library, storage use, and source-rights labels.
7. **Equalizer:** fully working DSP controls and presets.
8. **Artist / Album / Playlist details:** polished artwork, metadata, track lists, and actions.
9. **Radio:** station discovery and currently playing metadata.
10. **Settings:** playback, audio, appearance, library, downloads, privacy, providers, accessibility, and open-source information.

## Now Playing screen requirements

- Clear title, artist, album, and source.
- High-quality artwork with tasteful background adaptation.
- Prominent play/pause and skip controls.
- Seek bar with elapsed and remaining/total time options.
- Shuffle, repeat, queue, favorite, and playlist actions.
- Lyrics entry point.
- Audio quality/source details without misleading badges.
- Output-device route and volume access where supported.
- Optional compact/minimal player layout.
- Smooth transition between compact and expanded player.
- Large, reachable touch targets and accessible labels.

## Navigation and interaction

- Bottom navigation or another well-tested mobile navigation model.
- Mini-player that remains accessible while browsing.
- Predictable Back behavior.
- Fast launch and no unnecessary splash-screen delay.
- Skeleton/loading states only when needed; avoid fake loading animations.
- Every button and menu item must perform a real action or be clearly disabled with an explanation.
- Support edge-to-edge layout and system bars correctly.
- Make tablet and foldable layouts adaptive where reasonable.

---

# 10. Accounts, sync, and social features

The core app must work without an account.

Optional capabilities may include:

- Encrypted backup and restore of playlists, settings, and library metadata.
- User-controlled sync across devices.
- Open protocols or self-hostable sync backend where practical.
- Optional scrobbling integrations through official APIs.
- Shareable playlist links that contain references, not unauthorized audio copies.
- Friend activity or collaborative listening only as an opt-in feature with a clear privacy model.

Do not make social functionality a dependency for playback. Do not build a mandatory proprietary backend just to play local or free licensed music.

If a backend is required, document hosting costs, rate limits, deployment, privacy, data retention, and self-hosting. Do not promise that a community-hosted service will be free forever without a credible operating model.

---

# 11. Privacy and security

Privacy must be a product feature, not a marketing sentence.

- No mandatory sign-in.
- No ads or ad-tracking SDKs.
- No sale of personal data.
- No hidden analytics or fingerprinting.
- Optional anonymous crash reports only with clear consent and an easy opt-out.
- Keep listening history local by default.
- Provide clear actions to delete search history, play history, cached metadata, provider tokens, and downloaded files.
- Store credentials and tokens using Android Keystore-backed protection where appropriate.
- Use secure OAuth flows and never store provider passwords.
- Enforce HTTPS and appropriate network security configuration.
- Validate remote metadata and downloaded content.
- Protect against path traversal, malicious filenames, malformed media files, and unsafe archive extraction.
- Do not log access tokens, private URLs, or sensitive user data.
- Request the minimum Android permissions necessary.
- Provide a readable privacy policy and a clear permissions explanation.
- Document every third-party SDK and network destination.

---

# 12. Accessibility, localization, and inclusion

- TalkBack semantics for all controls.
- Logical focus order and keyboard navigation where relevant.
- Scalable text and support for Android font scaling.
- High-contrast support and color choices that do not rely on color alone.
- Reduced-motion option.
- Large touch targets.
- Clear accessible names for icon-only buttons.
- Captions/lyrics text scaling.
- Localization-ready strings; do not hard-code user-facing text in composables.
- Correct handling of right-to-left layouts.
- Unicode-safe metadata and international artist names.
- Respect device language, date, and time formats.

---

# 13. Performance, reliability, and battery

Set measurable targets and test on representative low-, mid-, and high-end Android devices.

- Fast cold start and fast resume.
- No main-thread disk or network operations.
- Smooth scrolling for large libraries.
- Efficient artwork caching with bounded memory use.
- Incremental library scans and cancellation support.
- No repeated full-library scans without a reason.
- Low idle battery consumption.
- No audio glitches during ordinary navigation.
- Graceful recovery after process death, network changes, and audio-route changes.
- Correct handling of very large playlists and libraries.
- Bounded retry behavior; never create infinite retry loops.
- Structured logs that are useful for debugging but protect user privacy.
- Clear diagnostics for unsupported formats, source errors, and output limitations.

Track performance metrics in development builds and document the tested device matrix. Do not claim universal performance based on one emulator.

---

# 14. Error handling and user trust

Every source, download, decoder, and playback failure must result in a comprehensible state.

Examples:

- “This provider does not permit downloads for this track.”
- “This service requires its official app for playback.”
- “The source is temporarily unavailable. Your local music is still available.”
- “This file format is not supported on this device.”
- “The downloaded file failed its integrity check and was removed.”
- “Hi-res output is unavailable on the current audio route.”

Provide retry actions when useful, but never hide the underlying reason. Distinguish network failure, provider restriction, rights restriction, unavailable content, authentication failure, and unsupported device capability.

---

# 15. Open-source project requirements

The repository must be ready for public contributors and real users.

Include:

- A clear project name and professional README.
- A concise feature overview and accurate screenshots.
- Build instructions from a clean checkout.
- Supported Android versions and tested devices.
- Architecture documentation.
- Music-provider integration and rights-compliance documentation.
- Privacy policy and permissions explanation.
- Dependency inventory and license notices.
- Contribution guide, code of conduct, issue templates, and pull-request template.
- Security policy and responsible disclosure instructions.
- Changelog and release notes.
- Automated formatting, lint, unit tests, and build checks in CI.
- Signed release build guidance without committing signing secrets.
- Reproducible build practices where practical.
- Clear separation of app code license from third-party music/content licenses.

Choose a recognized OSI-approved license such as Apache-2.0 or GPL-3.0 and explain the implications. Do not call the project open source if important app functionality is withheld in a closed module.

Do not bundle copyrighted music, artwork, or lyrics in the repository unless redistribution is explicitly permitted. Use original, generated, public-domain, or properly licensed placeholder assets.

---

# 16. Testing and quality gates

The app is not complete merely because it compiles or looks correct in screenshots.

## Unit tests

Cover:

- Playback state transitions.
- Queue ordering, shuffle, and repeat behavior.
- Playlist operations.
- Metadata parsing and normalization.
- Download permission and rights checks.
- Download resumption and integrity validation.
- Provider capability handling.
- OAuth/token expiry behavior where relevant.
- Settings persistence.
- Library filtering and sorting.
- Error-state mapping.

## Integration and instrumented tests

Cover:

- Local audio playback and seeking.
- Background playback and notification controls.
- Lock-screen and media-session controls.
- Audio focus interruptions.
- Headphone/Bluetooth disconnect behavior.
- Process death and playback restoration.
- Library import and rescan.
- Download lifecycle for a test source that explicitly permits downloads.
- Offline mode.
- Database migrations.
- Accessibility semantics for primary flows.

## Manual test matrix

Test at minimum:

- A low-end Android device.
- A current mid-range device.
- A modern flagship device.
- Different Android versions within the declared support range.
- Bluetooth and wired audio routes where available.
- Network loss and recovery.
- A large local library.
- Corrupt and unsupported media files.
- Dark mode, light mode, large font size, and TalkBack.

## Release gates

Do not label a build production-ready until:

- No known critical playback or data-loss defects remain.
- All visible primary controls work.
- There are no placeholder screens masquerading as finished features.
- Core playback works without an internet connection for local files.
- Permissions and background playback comply with current Android requirements.
- No prohibited content extraction or provider circumvention exists.
- Tests and CI pass.
- Privacy disclosures match actual app behavior.
- The release has been installed and exercised on physical hardware.

---

# 17. Implementation strategy

Build in deliberate phases. Keep the application runnable at the end of each phase.

## Phase 1 — Reliable native music player

- Establish the project, architecture, design system, and CI.
- Implement local file access and a library browser.
- Implement Media3 playback, queue, media session, foreground service, notification, audio focus, and headset controls.
- Build Home, Library, Now Playing, Queue, and Settings.
- Add basic playlists, favorites, search, and playback persistence.
- Test on physical devices.

**Exit criterion:** users can import their own music and enjoy reliable background playback without creating an account.

## Phase 2 — Offline and audio excellence

- Add permitted download management.
- Add advanced metadata handling and playlist import/export.
- Add equalizer and supported DSP tools.
- Add lossless/high-resolution format handling and honest quality reporting.
- Add lyrics for embedded and properly licensed sources.
- Add Android Auto and other supported system integrations.

**Exit criterion:** local and authorized offline listening are dependable, and audio features work rather than merely appearing in the interface.

## Phase 3 — Free legal catalog and provider framework

- Implement the provider adapter contract.
- Integrate one or more verified legal free catalogs.
- Add source-aware discovery and search.
- Add attribution and license handling.
- Add optional compliant third-party provider connections.
- Add provider capability/status screens and graceful failure handling.

**Exit criterion:** a new user can discover and play real, legally accessible free music immediately, with every source restriction shown accurately.

## Phase 4 — Premium discovery and personalization

- Add smart playlists and advanced filters.
- Add transparent recommendations and curated collections.
- Add radio where rights and provider terms permit.
- Add optional backup/sync and scrobbling integrations.
- Refine animations, adaptive layouts, accessibility, and localization.

**Exit criterion:** discovery and organization are polished without compromising privacy or playback reliability.

## Phase 5 — Public release quality

- Complete security and privacy review.
- Complete regression, performance, and battery tests.
- Finalize docs, licensing, release automation, and issue templates.
- Publish source code and a signed installable release.
- Provide a transparent known-limitations page and provider status page.

**Exit criterion:** another developer can clone, build, understand, and contribute to the project, and users can install it with confidence.

---

# 18. Required deliverables from you

Do not stop after writing a plan. Produce the actual project.

1. A complete Android Studio project with a clean, maintainable architecture.
2. All source code for implemented features.
3. A working debug APK and a documented release build process.
4. Unit, integration, and UI tests for critical functionality.
5. CI configuration that builds and tests the project.
6. README, architecture guide, provider-compliance guide, privacy policy, contribution guide, and license files.
7. A feature matrix showing what is implemented, tested, partially supported, or not supported.
8. A provider matrix showing each source's allowed operations: metadata, previews, full playback, downloads, offline playback, attribution, and authentication.
9. A device/Android compatibility matrix based on actual tests.
10. A list of known limitations, external dependencies, and any ongoing hosting costs.

For every milestone, state:

- What was implemented.
- Which files/modules changed.
- How to build and run it.
- Which tests were run and their actual results.
- Which features are incomplete or constrained by provider policy or Android hardware.
- Any blockers that require credentials, API approval, licensing, or external infrastructure.

Never fabricate test results, provider approvals, API credentials, benchmarks, or completed features.

---

# 19. Strict engineering rules

- Functionality before visual decoration.
- Do not create dead buttons, fake toggles, placeholder downloads, simulated streaming, or hard-coded “now playing” data.
- Do not silently substitute a different song when a requested source is unavailable.
- Do not claim “lossless,” “Hi-Res,” “offline,” “unlimited,” or “free forever” unless the claim is demonstrably true for that specific source and capability.
- No unauthorized stream extraction, DRM circumvention, paywall bypass, or provider-policy evasion.
- No mandatory login for local playback or the app's core features.
- No ads, tracking SDKs, or hidden telemetry.
- No unnecessary permissions.
- No unbounded retries, memory leaks, or main-thread I/O.
- No swallowing exceptions without logging a safe diagnostic and showing an appropriate user state.
- No storing secrets in source control.
- No claiming production readiness without device testing.
- Use dependency injection and testable abstractions; avoid giant activities, giant composables, and monolithic manager classes.
- Keep UI state observable and lifecycle-aware.
- Handle empty, loading, success, partial-success, and error states deliberately.
- Favor stable, documented APIs over brittle workarounds.
- Ask for missing provider credentials or approvals only when truly required; local playback and the first usable app must not depend on them.

---

# 20. Definition of “God-Tier” success

The finished product should satisfy all of the following:

- A first-time user can open the app and immediately play a legally available free track or their own local music.
- Local playback is dependable, polished, and fully usable without an account or internet connection.
- The music library, queue, playlists, search, downloads, and settings behave consistently.
- Audio quality information is precise and honest; no fake enhancement claims.
- Permitted offline content can be downloaded, managed, and played without network access.
- Third-party integrations obey their official rules and communicate limitations clearly.
- The app is fast, battery-conscious, accessible, privacy-respecting, and visually excellent.
- The source is genuinely open, documented, buildable, and testable by the community.
- No essential control is decorative, no content rights are misrepresented, and no user is tricked into believing a restricted feature is available.

**Final instruction:** Build the best lawful, free, open-source Android music player you can. Make it feel like a premium product in every interaction, but never trade correctness, audio integrity, user trust, or content rights for a flashy feature list. Start by inspecting the development environment, selecting compatible stable dependencies, and creating the runnable project foundation. Then implement the phases in order, continuously building and testing the app. Do not mark a feature complete until it works on a real Android device or has an explicitly documented reason why physical-device validation is pending.
