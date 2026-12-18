# Development guide

Start with the [Android](android/README.md) or [Windows](windows/README.md) build and test commands. Keep fixes reproducible without a scale whenever possible.

## Testing changes

1. Use synthetic input. Cover unstable readings, a valid lock, a repeated final result, missing optional fields and failed contact. One session should produce one entry.
2. For Android listener changes, check Manual with the app visible and hidden, Always with the screen locked, and both boundaries of a scheduled window. Check for a stopped scanner outside the window. Restore your usual settings afterwards.
3. For profile or chart changes, check an empty history, several readings in one day, missed days and a birthday. A missing measurement must never become a zero.
4. Describe the platform, Android or Windows version, scale model and checks run. Distinguish device tests from simulated results.

Please discuss substantial changes with the maintainer first. Weigh In uses the [MIT licence](LICENSE). Do not submit third-party code without its provenance and required notices.

## Before public release

- Check attribution and dependency notices.
- Review Git history, test data and any images for sensitive information.
- Verify installation and updates from a clean checkout. Decide on a durable release signing key and keep that key outside Git.
- Test the published build instructions and document any device-specific caveats.
