# Walkthrough - FreeGamesClaimer Enhancements

Completed all 10 requested feature updates and UI/UX refinements:

1. **Hero Header Removal**: Removed `HeroHeader` from `OffersTab` and replaced it with a streamlined action header with live status updates.
2. **Immediate Claim Status Updates**: Configured `escalationLauncher` to automatically call `refresh()` upon returning from `EscalationActivity`, ensuring claim buttons update to owned/in-library immediately.
3. **Consolidated Free Section**: Removed the "More free games" section and consolidated all free games under a single `"Free"` section.
4. **Sales Section & Discount Filter**: Removed the "Search" link, added a dedicated `"Sales"` section showing filtered deals based on the newly added settings threshold.
5. **Sales Notification Threshold Setting**: Added a setting for minimum sales discount percentage required to trigger notifications (`ClaimWorker`).
6. **Free Game Tap Notification Setting**: Added a setting toggle for whether to notify when free games require a manual tap/confirmation (`ClaimEngine`).
7. **Prime Linked Accounts Filter**: Added a setting to filter out Prime Gaming offers requiring linked Epic/Steam accounts when unlinked.
8. **Game Store Selection Setting**: Added active store selector toggles (Epic, Steam, GOG, Prime) controlling lists and queries.
9. **Live Progress Feedback**: Added step-by-step progress status messages during discovery and sales searches (e.g., "Querying Epic Games Store for free offers...", "Querying Steam specials...", etc.).
10. **Fixed-Width Price Display**: Added `widthIn(min = 92.dp)` to the price container in `SaleRow` to accommodate `$100.00` digits stably without jitter.
