# Weigh In for Android

## Build and install

Use JDK 17, Android SDK platform 37.0, build tools 36.0.0 and 37.0.0, and Android platform tools. Set `JAVA_HOME` and `ANDROID_HOME` or open this folder in Android Studio. The Gradle wrapper downloads the pinned Gradle distribution on first use.

From this directory on Windows, run

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On macOS or Linux use `./gradlew` in place of `.\gradlew.bat`. Installation needs a connected, authorised device. The build targets Android 17 and supports Android 12 or newer. The current Android Gradle plugin may warn that its tested compile SDK is 36.1.

**Keep the signing key if you need to update in place.** A different developer machine normally generates a different debug key. Do not uninstall a copy containing history you want to keep. See [Privacy](../PRIVACY.md).

## Listening

| Mode | When the scanner runs |
|---|---|
| Scheduled | Whenever Weigh In is visible, plus daily background listening from 05:00 until just before 08:00 by default. Tap **From** and **Until** to change it. Overnight windows are supported. |
| Always | Throughout the day, including while locked. |
| Manual | Only while Weigh In is visible. |

For an extra weigh-in outside your schedule, open Weigh In on any tab and step on the scale. Keep the app visible until the confirmation. Leaving the app or locking the phone stops the scan outside the window. Inside the window it continues in the background. The listening mode, upcoming alarms and trend filter stay unchanged. All saved readings follow the same sync and backup preferences.

Allow **Nearby devices**. Tap **Allow precise timing** to grant Alarms & reminders. Without this permission Android can delay starts or stops. Schedule times use the phone’s local clock. Weigh In recalculates the next boundary after clock changes, a restart or an update. Reopen the app after force-stopping it.

Background listening uses a filtered Bluetooth scan. The default window allows three hours of background scanning per day. Keeping the app visible outside that window adds foreground scanning time. Battery savings will vary. When pings are enabled a connected-device service supports background audio. Allow notifications to see the quiet listening indicator.

## History and trends

**History** lists all recorded weigh-ins, most recent first. To remove a reading, swipe left or tap **Delete**, check the timestamp and weight, then confirm. The app removes only that entry, including its impedance and pulse, and recalculates the charts. Deletion is permanent. Tap **Cancel** to keep it.

**Trends** remembers the last range you chose across charts and app restarts. Choose 7, 30 or 90 calendar days or **All** for the entire history. **Trend hours** starts at 05:00 and ends just before 08:00. Adjust the times or enable **All day** to include later readings. This filter uses the phone’s current time zone and does not change the listening schedule.

- Each point averages that day’s matching readings for the selected metric. Missing values are skipped. Dashed lines bridge days with no data.
- Tap the chart to see the nearest point. Change compares the first and last daily means. For fat, “pp” means percentage points.
- **Days elapsed** is the calendar difference between the first and last points, including gaps. **Days measured** counts distinct dates with readings. Two readings on Monday and Friday give 4 days elapsed and 2 days measured.
- Weekly averages start on Monday and give each recorded day equal weight. Check the number of days shown when comparing a partial week.

**Set profile** takes height in cm, date of birth, sex and an optional P3 athlete setting. Age is calculated on the day of each reading. A saved profile enables [body estimates](../docs/estimates.md) for existing and future entries with usable impedance. Changes apply to all entries. **Edit profile → Clear profile only** removes the profile and leaves the measurements intact.

### Weight history from other apps

On **Trends → Weight**, tap **Preview** next to **Health Connect history**. Allow reading weight and, if available, past data. Check the number of additional readings and date range, then choose **Show in Trends**. This selects **All** dates while respecting the current trend hours. Turn on **All day** if older weights were recorded at different times.

The chart reads weight records already on this device in Health Connect. The source app must have written them there. [Historical access](https://developer.android.com/health-and-fitness/health-connect/read-data) allows the chart to look back beyond the most recent 30 days. Without that permission the chart checks the last 30 days. Reopen the weight chart to refresh.

The graph skips this app’s own exports, prefers local readings at the same timestamp, and treats equal weights to 0.01 kg within a minute as duplicates. Turning off the history switch hides external readings without changing any records.

Select a point and tap **Review this day** or choose **Review weights** to see other apps’ entries across all hours. Sort by **Highest** or **Lowest** to check outliers. **Hide** excludes one entry from the chart and weekly averages. Choose **Hidden → Show** to undo. These choices are local to this device.

For permanent removal, **Delete in Health Connect…** identifies the entry and opens Health Connect. Under **Data and access → Body measurements → Weight**, find the matching date, time and weight. Use the menu beside that [specific entry](https://support.google.com/android/answer/12201232?hl=en) to delete it. The source app may retain or republish it. Manage Weigh In’s own readings under **History**.

### Heart rate and body fat from other apps

Under **Trends → Heart rate** or **Trends → Body fat**, tap **Connect** and grant read permission for that type. Each chart has its own switch. Select **All** for the full date range and **All day** if measurements fall outside your trend hours. Historical access is required beyond 30 days. Only records already written to Health Connect by another app are available.

Choose a source if multiple apps have contributed. **Fill gaps** is the default. It shows Weigh In readings even if no other app has data in the selected range, then uses the selected source for missing days. **Source only** explicitly excludes Weigh In readings. Each chart remembers this choice. Tap the chart to see the source for that day and the number of external samples where applicable. Turn off **Health Connect history** for just the local chart.

Heart rate shows the mean of individual samples inside the time window. A wearable may include exercise or sleep. These are different conditions from a pulse at weigh-in. Body fat uses the percentages reported by the source and works without a profile. Different scales and equations can produce different estimates. Health Connect has no corresponding [record type](https://developer.android.com/health-and-fitness/health-connect/data-types) for raw impedance or the P3 model’s muscle estimate. Lean body mass is a different quantity.

## Sync and backup

Both connections are optional. The time filter in Trends has no effect on exports. Confirmations and pings report successful local saves. Background exports can take longer.

### Google Health

1. Open **Sync**. Choose weight, heart rate and/or body fat and tap **Connect to Health Connect**. Grant write access for the selected types. On Android 12 and 13 you may need to install Health Connect first.
2. In Google Health, go to **Connections → Partner apps** and [set up Health Connect](https://support.google.com/googlehealth/answer/14506680?hl=en). Allow Google Health to read the same types. If another app already exports this scale, choose just one source to avoid duplicates.
3. New readings are eligible from the moment you enable each type. Review History before choosing **Include older weigh-ins** to include earlier and restored entries. Use **Sync now** to retry pending changes and check the status in both apps.

Weigh In writes a single heart rate sample using the weigh-in timestamp. Body fat uses the Wu estimate when available. The P3 estimates and raw impedance stay out of Health Connect. See [Google’s list of supported types](https://support.google.com/googlehealth/answer/14506680?hl=en).

Each measurement type and timestamp has a [stable client record ID](https://developer.android.com/health-and-fitness/health-connect/write-data). Deleting a weigh-in queues removal of this app’s corresponding exports for enabled types. **Stop sharing** leaves earlier exports in place. Other services may retain copies. Check Health Connect permissions to revoke access.

### File backup and restore

1. Choose **Sync → Set up automatic backup**. In the [Android file picker](https://developer.android.com/training/data-storage/shared/documents-files), choose the intended Google Drive account and a private folder, then save the new CSV. Choosing Downloads keeps it on this device. Use **Save a one-off copy** for a dated snapshot.
2. Automatic backup rewrites the linked file when entries change, including deletions. Keep a separate snapshot before major edits. **Back up now** retries a write. Check Drive to verify upload. If the provider cannot retain write access, use one-off copies. **Disconnect** keeps the existing file.
3. Choose **Restore from backup** and select an unedited Weigh In CSV. The app checks the checksum and shows how many missing entries can be added. Confirm to merge by timestamp. Current entries win. Restoring an older snapshot can bring back deleted entries. Enable Health Connect history sharing only for data you wish to export.

Backups contain plain-text timestamps, weights, impedance and pulse. Profile details, estimates, permissions and settings are excluded. Set up the profile again to recompute estimates. The checksum detects damage but does not authenticate a file. Restore only trusted backups.

## Sound and troubleshooting

- **Preview all three pings** plays the notes in order. Low means saved weight, middle means impedance, high means heart rate. Turn off **Louder pings** for shorter, softer sounds.
- **Use alarm volume** follows the alarm slider independently of the ringer. Check whether your [Pixel mode permits alarms](https://support.google.com/pixelphone/answer/6111295). Android can still [restrict background audio](https://developer.android.com/about/versions/17/changes/bg-audio).
- If the scale is missed, open Weigh In before the scale wakes. Check Bluetooth, permissions and the listening hours for locked-screen use. If a reading has no extras, the scale may have lost contact or the phone may have missed a broadcast.
- The project uses Kotlin, Compose and local preferences. Tests under [app/src/test](app/src/test/kotlin/app/weighin/c20) use synthetic frames. They do not need a scale.
