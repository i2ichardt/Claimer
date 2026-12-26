# Free Games Claimer 🎮

An open-source Android application that automatically discovers 100% free PC games and giveaways across major stores, helping you claim them or redeem activation keys directly on your phone.

**Supported Stores**:
- 🎁 **Epic Games Store** (Weekly giveaways)
- 💨 **Steam** (Free-to-keep promotions & SteamDB sales)
- 👾 **GOG.com** (Free giveaways & DRM-free sales)
- 👑 **Amazon Prime Gaming** (Included with Prime promotions & activation codes)

---

## ✨ Features

- **Automated Free Game Discovery**: Continuously pulls 100% free promotions and deals from official feeds and APIs without tracking or telemetry.
- **Visual Pricing & Deal Badges**: All game bubbles and cards feature crossed-out normal retail prices (`$19.99`), discount percentage badges (`-100%`, `-75%`), and active sale prices.
- **In-App Store Web Viewer**: Tap any game image or card bubble to navigate directly to its official store page in a clean, full-screen browser with a circle-themed floating back button (`←`) to instantly return to the app.
- **Game Keys Vault**: A beginner-friendly manager to store, copy, and activate 16-25 character activation codes (from Prime Gaming, Humble Bundle, Fanatical) with 1-tap store redemption presets.
- **Smart Background Worker**: Configurable periodic checks (every 6h, 12h, or 24h) via Android WorkManager to auto-claim GOG and Steam giveaways.
- **Price Drop Alerts**: Configurable alerts for wishlist-level discounts ($\ge 70\%$ off) and limited-time sales.
- **Privacy & Security First**: Cookies and sessions are stored in hardware-backed encrypted storage on your device (`EncryptedSharedPreferences` / Android Keystore). Passwords are never stored, and credentials never leave your phone.

---

## 📖 How-To Guide

### 1. Installation
1. Go to the [Releases](https://github.com/i2ichardt/Claimer/releases) page.
2. Download the latest `claimer-x.x.x-release.apk`.
3. Open the downloaded file on your Android device and confirm installation (allow "Install from Unknown Sources" if prompted).
4. The app includes an in-app updater under **Settings** that notifies and downloads new releases automatically.

### 2. Linking Accounts (Logins Tab)
To auto-claim games or preserve checkout sessions:
1. Tap the **Logins** tab in the bottom navigation bar.
2. Select **Connect** next to any store (**Epic Games**, **Steam**, **GOG**, or **Prime**).
3. Complete the standard login in the in-app secure web dialog.
4. Your session cookies will be captured and encrypted locally on your device.

### 3. Claiming Free Games
- **One-Tap Discovery**: On the **Offers** tab, tap **Claim now** to check for current free games and automatically process eligible offers.
- **Hands-free claims**: Epic games and GOG homepage giveaways are claimed in the background once you are signed in. The app only presses "Get" and "Add to library", and stops if a price appears.
- **Browser Escalation**: If an offer needs a captcha, a new sign-in, or a Prime Gaming claim, the app opens the official store page in the full-screen viewer. Once confirmed on the store page, tap the compact **✓ Claimed** pill at the top, or tap the circle back button (`←`) to return.
- **Filter by Store**: Use the top filter chips (`All Stores`, `Epic Games`, `Steam`, `GOG`, `Prime`) to filter the catalog.

### 4. Using the Game Keys Vault
Amazon Prime Gaming and bundles often distribute standalone activation keys rather than directly binding games to your account:
1. Tap the **Keys** tab.
2. Tap **＋ Add New Game Key**.
3. Choose your platform (**GOG**, **Steam**, **Epic**, or **Prime**) — the official store redemption URL is auto-filled for you!
4. Enter the Game Title and paste your code, then tap **Save Key to Vault**.
5. When ready to redeem:
   - Tap **Copy** to copy the code to your clipboard.
   - Tap **Redeem in Store →** to launch the store's activation page in the app and paste your code.
   - Tap **✕** to remove the key after activation.

### 5. Notifications & Price Alerts
- Under the **Settings** tab, toggle **Price Drop Alerts** to receive notifications when massive deals ($\ge 70\%$ off) or surprise freebies go live.
- Adjust check frequency on the **Logins** tab (`6h`, `12h`, `24h`).

---

## 🛠️ Building from Source

### Prerequisites
- Android Studio Ladybug / Meerkat / Hedgehog or newer
- JDK 17 or JDK 21
- Android SDK 34 (Android 14)

### Command Line Build
Clone the repository and build the release APK:

```bash
git clone https://github.com/i2ichardt/Claimer.git
cd Claimer
./gradlew assembleRelease
```

The output APK will be generated at:
```
app/build/outputs/apk/release/app-release.apk
```

---

## 🔒 Security & Safety Note

- This application performs requests directly from your device to the official store endpoints.
- Sessions and cookies are encrypted using Jetpack Security (`androidx.security.crypto`).
- This app does not bypass CAPTCHAs or automate monetary checkouts. Free claims stop at any price, and captchas are handed to the user. Epic claims confirm you are over 18 and accept the game's license agreement, and GOG giveaway claims agree to GOG's marketing emails. Each can be turned off under Settings.

---

## 📄 License
This project is licensed under the open-source MIT License.
