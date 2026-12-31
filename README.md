# Mellon Music

Android-first personal music player and discovery app.

## Product direction
- Spotify-inspired minimal interface with selectable visual themes.
- Theme presets: Minimal Dark, Liquid Glass, and Famm Edition.
- Unified search across multiple available music catalogs and sources.
- Manual library management and offline playback for tracks the user is permitted to save.
- Synchronized lyrics when available.
- Listening history, equalizer, local audio import, artwork and lyrics lookup.
- Personalized recommendations that learn from listening activity.

## Initial implementation
The first milestone is a native Android app shell built with Kotlin and Jetpack Compose. It will establish navigation, theme selection, a persistent mini-player layout, and clear boundaries between catalog search, local media, playback, and recommendations.

## Important source constraints
Availability, playback, and offline saving depend on each provider's API and content permissions. The app will not bypass DRM, paywalls, or provider restrictions.
