# Free Games Claimer Android

Native Android app that periodically discovers and claims free-to-keep games on **Steam**, **Epic Games Store**, **Amazon Prime Gaming (Luna)**, and **GOG**.

Built as a clean-room Two-Tier Hybrid Claimer:
- **Tier 1**: Silent background WorkManager + authenticated HTTP claims (GOG first).
- **Tier 2**: Notification-driven in-app WebView escalation for CAPTCHA, OTP, or expired sessions.

## Phase 1 Status (Foundation)
- [x] Project scaffold (Kotlin + Jetpack Compose)
- [x] WebView cookie capture for all four stores
- [x] GamerPower + Epic freeGamesPromotions discovery
- [x] GOG `/giveaway/claim` HTTP claimer scaffold
- [ ] Proto DataStore + Tink encrypted vault
- [ ] Room + SQLCipher persistence
- [ ] WorkManager scheduling + notifications
- [ ] Steam addFreeLicense + Epic GraphQL (Phase 2)

## Building
1. Open in Android Studio (Hedgehog or later).
2. Sync Gradle (minSdk 26, targetSdk 34).
3. Run on device/emulator.
4. Grant notification permission when prompted.

## Important
- **Use at your own risk.** Automating claims may violate store Terms of Service.
- Prefer Cookie/Token-Only mode; never store passwords unless you explicitly opt in.
- GamerPower attribution is required.
- Sessions stay on-device only.

## References (behavioral only)
See DESIGN.md for the full architecture, risk matrix, and phased roadmap. Upstream projects (vogler/free-games-claimer, spin311/epic-free-games-claim, GameNative) were used as behavioral references only to avoid copyleft issues.

## License
MIT (scaffolding). Store-specific claim logic is clean-room.