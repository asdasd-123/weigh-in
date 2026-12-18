# Weigh In

A local Bluetooth weight tracker for the **eufy Smart Scale C20 (T9130)** on Android and Windows.

> [!WARNING]
> I vibe-coded this entire app to make my morning weigh-in quicker. I haven't looked at a single line of code. I did, however, get on and off the scales quite a lot.
>
> It works for me, but there's a good chance it's full of bugs. Check your first few readings against the scale and keep a backup of any history you care about.
>
> Even this warning was vibe-coded. If you've read this far, you're one up on me.

**Still fancy giving it a go?** Point your AI coding assistant at this repo and ask it to build and install Weigh In on your Android phone or Windows PC. You'll have to do the standing on the scales bit yourself.

## Why use Weigh In instead of EufyLife?

On Android, your morning weigh-in can be as simple as stepping on the scale, listening for a ping and stepping off. Your phone can stay locked throughout.

- **Know when you’re done.** The first optional ping confirms your weight is saved. You can step off as soon as the scale settles, or stay on to add impedance and heart rate to the same entry.
- **Limit battery use.** Scheduled mode restricts background Bluetooth scanning to the hours you choose. By default, that’s just three hours a day, from 05:00 to 08:00.
- **Weigh in any time.** Outside your usual hours, open the app and step on the scale. Your schedule stays exactly as you set it.

[Android setup](android/README.md) · [Windows setup](windows/README.md) · [Bluetooth protocol](docs/protocol.md) · [Privacy](PRIVACY.md) · [Contributing](CONTRIBUTING.md)

## Android screenshots

<p align="center">
  <img src="docs/screenshots/scale.png" width="32%" alt="Scale showing a saved weight, impedance, heart rate and scheduled listening">
  <img src="docs/screenshots/history.png" width="32%" alt="History with individual weigh-ins and swipe-to-delete controls">
  <img src="docs/screenshots/trends.png" width="32%" alt="30-day weight trend with dashed lines for gaps and separate counts for days elapsed and days measured">
</p>

These screenshots use a fictional profile and sample measurements.

## Pick a reader

| | [Android](android) | [Windows](windows) |
|---|---|---|
| Requirements | Android 12 or newer, Bluetooth LE | Windows x64 with Bluetooth LE and .NET 8 Desktop Runtime |
| Listening | Scheduled, Always or Manual | While the window is open |
| Feedback | Live display and optional confirmation tones | Live display |
| History | Local history with individual deletion, daily charts and weekly averages | Local CSV files and weekly averages |
| [Body estimates](docs/estimates.md) | Optional profile and two estimation models | Optional profile and two estimation models |
| [Sync and backup](android/README.md#sync-and-backup) | Optional Health Connect export and file backup with restore | Local files |

The two apps keep independent histories. Neither needs a Weigh In account. On Android you can choose to share measurements with Google Health through Health Connect and back up your history to a private file in Google Drive. Both options start off. This community project has no affiliation to eufy or Anker.

## First weigh-in

1. Build the app using one of the setup guides above. Enable Bluetooth and leave EufyLife closed for the first test.
2. On Android, allow **Nearby devices** and leave Weigh In open. The default **Scheduled** mode supports a weigh-in at any time while the app is visible. On Windows, open Weigh In.
3. Stand still until the reading locks. On Android the low note means weight has been saved. The middle and high notes confirm impedance and heart rate when available.
4. Compare the weight with the display and check that only one history entry appeared. With **Scheduled** selected, Android also listens while the phone is locked during your chosen hours. The default window is 05:00–08:00 local time.

## Reviewing progress

On Android, **History** shows every weigh-in. Swipe left or tap **Delete** to remove a visitor’s reading. **Trends** lets you compare morning readings while keeping later weigh-ins in your history. Tap a point to see the daily mean or scroll down to compare weekly averages. Add a local profile to estimate body fat and muscle from existing readings with impedance.

In **Trends**, preview [past weights](android/README.md#weight-history-from-other-apps) or connect [heart rate and body fat](android/README.md#heart-rate-and-body-fat-from-other-apps) from Health Connect. External readings appear only in Trends and its weekly averages.

## How it works

The scale advertises provisional readings before it marks the weight stable. Both readers use that signal instead of a timer. Neither writes to the scale. See the [field map and test sequence](docs/protocol.md) for decoder details and packet-loss handling.

## Limits

- Tested with the T9130, including a Pixel 8 Pro running Android 17. Other models, firmware revisions and phone power policies may behave differently.
- The scale broadcasts a measurement without identifying the person. A visitor can add an entry while listening is active.
- These apps are prototypes. Body estimates are model outputs and can change with hydration. They are unsuitable for diagnosis or for confirming small changes in muscle tissue.
- The repository backs up source code. It contains no personal history, Android signing keys or packaged releases. See [data and updates](PRIVACY.md) before reinstalling.

## Licence

Weigh In is available under the [MIT licence](LICENSE). Third-party components retain their [own licences and notices](THIRD_PARTY.md).
