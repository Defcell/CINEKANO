# JellyCine UI integration

Upstream: https://github.com/sureshfizzy/JellyCine
Revision: 2fe695baf4eddbb78bfee41eec7cfa140fce3c83
License: GNU GPL version 3. Upstream copyright and license notices are preserved. CINEKANO changes adapt presentation components to the existing native catalogues, account state and Media3 playback.

The combined application is distributed under GPLv3; existing MIT notices remain applicable to original components. The original CINEKANO MIT notice is retained in CINEKANO-original-MIT.txt. No Jellyfin backend, MPV or Discord code is required. No upstream brand assets are used.

The Android modules and Gradle wrapper live under android/. Shared scripts, services, documentation, website and historical source remain at repository root.

## Smartphone port in build 12

The source revision above is the basis for the following adaptations under android/app/src/main/kotlin/app/cinekano/ui/jellycine. Upstream phone paths are relative to ui/screens.

| Upstream source | CINEKANO adaptation |
| --- | --- |
| dashboard/DashboardContainer.kt | Curved bar, scroll transitions, floating search and destination items |
| dashboard/home/FeatureTab.kt and FeatureHeroSizing.kt | Large carousel, gradients and category dropdown with CINEKANO artwork and catalogues |
| dashboard/home/Dashboard.kt | Account sheet, media library, continue-watching and poster cards |
| dashboard/favorites/Favorites.kt | Horizontal sections for saved titles and subscriptions |
| dashboard/search/SearchContainer.kt, SearchResults.kt and Suggestions.kt | Search input, result cards and suggestions carousel |
| dashboard/settings/Settings.kt and auth/AuthScreen.kt | Profile card and sign-in form adapted for the anime account |
| detail/DetailScreen.kt and shared DetailActionButtons.kt | Header dimensions and playback progress action |
| player/ControlsOverlay.kt | Central playback controls, seeking, timing and upper actions backed by Media3 |
| player/TrackSelectionDialogs.kt | Audio choices and available quality overrides |
| dashboard/media/Discover.kt and CompactTopChrome.kt | Discover filters and header with profile access |

The current source revision and the screenshots in the upstream README differ in some navigation icons. The port follows the source for those icons. The subscriptions destination opens lists. The account sheet provides notifications and the anime calendar. Settings, list management, comments, genre selection, confirmation and playback options use CINEKANO actions. The compact player uses smaller controls. No Cast session, Jellyfin connection, clip feed, MPV, Discord or server administration is included.

Build 13 uses the smartphone season cards from `SeasonCard.kt` and the episode rows from `SeasonDetailScreen.kt`. Season selection opens its own view with the provider's episodes. When only series artwork is available it is used as the season image.

## TV port

The TV flavor uses the TV sidebar, landscape hero with source tabs, and remote-focused playback controls adapted from JellyCine's `tv` module at the same revision. Catalogue, search, collection and detail content still shares the CINEKANO Compose views and data adapters. The TV launcher supports D-pad navigation and starts playback in fullscreen. One signed APK contains `armeabi-v7a` and `arm64-v8a` libraries and declares API 25. Fire OS device compatibility is separate from build, manifest and automated tests.
