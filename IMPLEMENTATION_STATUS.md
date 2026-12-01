# NOBUZERO STREAM — Frontend integration status

## Scope of this revision

This revision intentionally focuses on the Android TV and Android Mobile frontend foundation. No backend/server infrastructure or real provider API is assumed. The current application uses a local frontend repository fixture so screens and interactions can be exercised while the future cloning-provider API contract is pending.

## Integrated frontend flows

- Home data loads from a local repository fixture.
- Mobile bottom navigation is state-driven: Home, Discover, Search, and My List.
- TV sidebar navigation is state-driven: Home, Movies, Series, Search, My List, and Settings.
- Search has debounced query handling and empty/result states.
- Selecting a media item opens a detail overlay and loads the detail contract.
- My List add/remove is persisted locally with SharedPreferences.
- Player overlay is connected to Media3 PlayerView and PlayerController lifecycle.
- Back closes the player first, then the detail overlay.
- Poster URLs are rendered when supplied by the provider; fallback artwork remains unchanged.
- Existing dark visual language, colors, typography, and core layout patterns are retained.
- `StreamingRepository` and `UserLibraryRepository` are the seams for swapping local fixtures with the future API adapter.

## Intentionally not represented as complete

- Real API integration and real catalog data.
- Actual video playback: `getStream()` reports that the provider API contract is not connected. The app does not fabricate stream URLs.
- Continue Watching history/resume persistence.
- Authentication, account/profile data, subscriptions, and remote watchlist sync.
- Real subtitle/audio selection and DRM, which depend on provider streams and license requirements.
- Build/device validation: this environment has no Android SDK, Gradle executable, Kotlin compiler, or Android device. Run the project build and TV/mobile tests in the Android development environment before accepting this revision.

## Next API integration point

Implement `StreamingRepository` against the signed/contracted provider API and implement `UserLibraryRepository` against the corresponding user-library contract. The Compose UI and ViewModel should remain independent of provider-specific DTOs.
