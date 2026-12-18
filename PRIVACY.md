# Data and privacy

The apps read Bluetooth advertisements locally. Neither requires an account. The Android manifest requests no Internet permission. No advertising or analytics SDK is included.

**Android.** Weight, timestamps, optional impedance and pulse are stored in app-private preferences, alongside separate listening and sound settings. The Android manifest disables standard app backup. Keep the same signing key for updates. Clearing storage or uninstalling can permanently remove history. Verify an optional file backup before changing devices.

**Health Connect exports.** Sharing starts off. Enabling it gives Weigh In write access to your chosen categories. A private local journal tracks the timestamps and values exported by Weigh In for updates and deletions. Connected apps such as Google Health can store copies in your account. Stopping sync does not erase earlier exports. Deleting entries while connected queues removal from Health Connect for enabled types. Review each connected service for retained copies.

**Health Connect history.** Weight, heart rate and body fat charts ask separately for read access and, where supported, historical access. Weigh In reads the selected metric only while the chart is in the foreground. The app saves display preferences, selected source app identifiers and identifiers for weights you choose to hide. External measurements stay in memory and are excluded from local history, Drive and exports. Switch off **Health Connect history** on each chart to stop displaying them. To revoke permissions, use Health Connect settings.

**Backup files.** The optional Android file picker allows access to a chosen file. Your chosen provider, such as Drive, handles cloud uploads. Each backup includes the full recorded history in plain text, including impedance and pulse where present. Anyone with access to the file can read it. Use a private location. Updates replace the linked snapshot. Prior versions and one-off copies may remain. Disconnecting stops automatic file updates.

**Android profile and deletion.** Optional date of birth, height, sex and athlete mode are saved locally. Trend hours are stored separately from listening hours. Estimates are calculated on demand. Removing a profile keeps the measurements. Confirming **Delete** in History removes one measurement and its associated values from the phone’s history and charts.

**Windows.** The app stores readings as plain-text CSV and settings as JSON under `%LOCALAPPDATA%\WeighIn-C20`. A profile can include date of birth, height, sex and athlete mode. The optional developer trace contains sensitive measurement bytes. Clearing a profile leaves the measurements intact.

**Nearby people.** Bluetooth advertisements can be detected by nearby receivers. The apps cannot establish who stepped on the scale. A name filter does not authenticate a device. The listening schedule can reduce unintended captures.

**Sharing.** Do not include real readings, screenshots with personal history, Bluetooth addresses, trace logs, keys or private settings in issues or Git commits. Use invented values in reproductions.
