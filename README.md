# Free Games Claimer

Android app that finds temporarily free games and claims the ones it can without leaving your phone.

Stores: Epic Games Store, Steam, GOG, and Amazon Prime Gaming (Luna).

## What it does

- Pulls current giveaways from the GamerPower filter API and Epic's public promotions feed.
- Signs you in once inside the app and keeps only the session cookies, encrypted on device. Passwords are not saved.
- GOG giveaways are claimed with a signed-in HTTP request.
- Steam package giveaways (`subid` in the URL) are claimed through the store free-license endpoint, capped at 25 activations per 90 minutes.
- Epic and Prime open a notification that loads the checkout page, because those stores usually show a captcha.
- A key list holds Prime codes you have to redeem by hand.
- A background check runs every 1, 6, 12, or 24 hours and again after reboot.

## Risk

Store automation can violate terms of service and can lock an account. Prefer a secondary account. This project does not bypass captchas.

GamerPower data is shown with attribution. The app does not resell that feed.

## Build

Open the project in Android Studio (AGP 8.2, JDK 17) and run it, or:

```bash
./gradlew assembleRelease
```

The release APK is signed with the debug key so it can be sideloaded. Pushing `main` runs GitHub Actions and attaches that APK to a prerelease.

## Layout

Claim discovery and store calls live under `app/src/main/java/com/example/freegamesclaimer/`. `ClaimEngine` is the silent pass. `EscalationActivity` is the in-app browser used when a claim needs you.
