# Nour Launcher 1.0 (Android)

Modern power-user Android 14+ Home Launcher built with **Kotlin + Jetpack Compose + Material 3 + Room + DataStore**.

## Highlights
- **3-Zone Horizontal Workspace (90 FPS GPU-Accelerated Transitions):**
  - **`00 Page` (Pre-Home):** Stacked widgets, live date/speed/monthly 1–30 data cycle tracker, and unlimited `+ Add Widget`.
  - **Freeform Multi-Page Home (1–9 pages):** 100% freeform pixel-level icon placement (no grid restrictions; faint dashed reference lines appear only while moving), 0.4s hold-to-catch with edge page-switching, frameless transparent 3-word popup (`Remove · Uninstall · Relocate`), 3 selectable Appearance presets, frameless icons, and live frameless RAM readout & one-tap RAM cleaner below Settings.
  - **`End Page (EP)`:** Artistic 2×2 smart category pods with 95% transparent accent-tinted mini clusters, multi-select batch drop, and A–Z search.
- **Center Dock Instant App Drawer:** Custom white squircle launcher icon in the Dock opening an instant-focus search bar + Most Recently Used + All Apps grid.
- **Universal Nour Sketch Rotary Knobs:** Brushed-aluminium hardware knobs with slow vertical drag (finger up = more, down = less) across all settings, Control Center, and the Floating Volume Knob HUD.
- **Hybrid Control Center & Global 3-Zone Pull-Down:**
  - Left-side pull-down (anywhere, in any app) → System Notifications
  - Center pull-down (Home) → Universal Search
  - Right-side pull-down (anywhere, in any app) → Nour Control Center
- **Multi Center:** Stacked 3D `-15°` standing app cards, swipe up to close individual apps, device-wide **Close All**, and pull down anywhere to return to Desktop.
- **Top Status-Bar Floated Speed Pill:** Live download speed overlay over all apps with knob-controlled X/Y placement and direct drag unlock (zero notification clutter).

## Nour RAM Widget

Add the widget from the Home widget picker or find its initial copy on the 00 Page. The battery dial shows charge level, the arrows show current network speeds, and **RAM used** shows the share of total RAM that Android reports as in use.

Open **Settings → RAM Widget** and choose the copy you want to edit. The live preview shows the colors, transparency, and used, available, and total memory. Changes save immediately. For a widget on Home 1, switch on **Beside the date** to place it in the date row. Switch it off to return it to the workspace. Tapping the widget also opens its appearance controls.

## Build

```bash
gradle assembleDebug
```
