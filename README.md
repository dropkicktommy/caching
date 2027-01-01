# spotQuest

- `core`: signed messages, text links, relay delivery, GPS trail and distance rules. No Android code.
- `lab`: throwaway Phase 0 test app for relays, links and overnight GPS.

Run `gradle :core:test` for the logic tests. GitHub Actions also runs the app on Android 12, 14 and 16 emulators.
- `core/race`: the race engine (arrival, teams, ties, prizes, phone swaps, cheat checks). `SimulatorTest` runs 10,000 races against an answer key; set `SIM_SEED` to try others.
