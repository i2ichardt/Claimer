# Design Document Summary

Full architecture extracted from the provided design document. This project implements a clean-room version of the recommended Two-Tier Hybrid Claimer.

## Architecture
- **Tier 1 (Silent)**: WorkManager CoroutineWorker → Discovery (GamerPower + Epic CDN) → authenticated HTTP claims (GOG first, then Steam addFreeLicense, Epic GraphQL).
- **Tier 2 (Escalation)**: High-priority notification opens pre-authenticated WebView at the exact checkout step for CAPTCHA / email OTP / session refresh.

## Key Technical Choices
- Language/UI: Kotlin + Jetpack Compose + Material 3
- Scheduling: AndroidX WorkManager
- Networking: OkHttp / Retrofit (or simple HttpURLConnection for Phase 1)
- Browser fallback: Android WebView + evaluateJavascript
- Persistence: Proto DataStore + Tink (credentials) + Room + SQLCipher (sessions, offers, logs, key vault)
- Auth default: Cookie/Token-Only (no password storage)

## Discovery Endpoints
- GamerPower: `https://www.gamerpower.com/api/filter?platform=epic-games-store+steam+gog&type=game`
- Epic: `https://store-site-backend-static-ipv4.ak.epicgames.com/freeGamesPromotions?locale=en-US&country=US`

## Per-Store Claim Paths
- GOG: GET `https://www.gog.com/giveaway/claim` with gog-al / gog_us cookies
- Steam: POST addFreeLicense with steamLoginSecure + sessionid
- Epic: GraphQL checkout + WebView fallback
- Prime/Luna: WebView JS on luna.amazon.com/claims/home

## Phased Roadmap
1. Foundation + Vault + GOG claimer + discovery
2. Steam + Epic WebView bridge + rate limiting
3. Amazon Luna + External Key Vault + TOTP + webhooks

See the original PDF design document for the full risk matrix, data model, and ToS notes.