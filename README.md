# NOBUZERO STREAM

Android TV-first streaming frontend with an Android mobile client and shared Kotlin core.

## Current frontend mode

The application currently runs against a local frontend repository fixture. This is intentional: the provider/cloning API contract is not available yet. The fixture makes navigation, search, detail, and local My List flows testable without inventing remote endpoints or fake stream URLs.

## Architecture

- `app`: application composition root, platform detection, Compose screens, and local frontend fixture.
- `core/domain`: provider-independent media models plus `StreamingRepository` and `UserLibraryRepository` contracts.
- `core/data`: future normalized REST provider adapter, remote configuration, provider resolver, and repository implementation.
- `core/api-contract`: stable provider boundary.
- `core/native-bridge`: JNI HTTP client and Rust manifest-inspection bridge.
- `core/media-core`: Media3/ExoPlayer controller.
- `core/zone-manager`: isolated zone lifecycle and load-state contracts.
- `core/focus-manager`: D-pad zone routing and focus history primitives.
- `core/back-manager`: priority-based Back dispatch primitive.
- `core/decoder-manager`: runtime Android `MediaCodecList` inspection.
- `core/cache`: bounded namespaced in-memory cache.
- `native/rust-engine`: Rust JNI implementation.

## Integrated UI

- Mobile: Home, Discover, Search, and My List navigation.
- TV: Home, Movies, Series, Search, My List, and Settings sidebar navigation.
- Media selection opens detail UI.
- My List is stored locally on device until a user-library API is contracted.
- Player UI is connected to Media3 and supports Back/close lifecycle.
- Poster images load when the provider supplies poster URLs.
- Loading, empty, and error states are represented in the UI state model.

## API integration

Implement `StreamingRepository` and `UserLibraryRepository` using the future provider contract. Keep provider DTOs and endpoint-specific parsing inside the data layer. Do not move API parsing into Compose screens or ViewModels.

The local fixture deliberately throws a clear message for stream resolution. Real playback becomes available only after a provider returns a valid authorized stream URL and required request headers.

## Build

Requirements: JDK 17, Android SDK 35, Android Gradle Plugin 8.7.3, and Gradle 8.9.

```bash
gradle assembleDebug
```

No Android SDK, Gradle executable, Kotlin compiler, or device is available in the current execution environment, so this source revision has not been build-verified. Build and run it on Android Mobile and Android TV before release.
