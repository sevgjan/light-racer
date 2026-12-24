# Racer

An 80s arcade racing game for the Light Phone III, drawn in 1-bit pixels. Three cars, five stages, a clock, and a rival waiting at the end of each stage.

<img src="screenshots/title.png" width="240"> <img src="screenshots/garage.png" width="240"> <img src="screenshots/race.png" width="240">

- Three invented cars, each unlock a step up: ARDESIA holds the road, PASSERO is small, quick and a little faster, RAZZO is the fastest. You start with ARDESIA; clearing stage 2 unlocks PASSERO and clearing stage 3 unlocks RAZZO, and you can switch cars before any stage, including when you continue a race.
- Five stages, each about two minutes: Coast road, Desert, Night city, Mountain pass and Midnight run. Each starts from a standstill after a 3-2-1 countdown, with 60 seconds on the clock; two checkpoints add time.
- Traffic doesn't end your run, it costs speed, and speed is time. Near the end of each stage one of the other cars appears, weaves to block you and fights back when you draw close; pass it and stay ahead to the finish line.
- Hold the left or right side of the screen to steer; the gas is always on and holding both sides brakes. Settings switch to slide steering with a GAS button. On the phone the camera button brakes (half press) and boosts (full press); the volume keys set the volume (with a bar on top), and Settings can have them, or the side wheel, steer instead.
- Tap the middle of the road to pause. Run out of time and you can try that stage again with the score you had when it started.
- Sound synthesised on the phone like an old sound chip: an engine whose note follows the revs (each car has its own voice), a quick lift and clunk on each gear change, wind and a rush as you pass cars, and short jingles written for the game. It plays at the phone's media volume.
- All art is drawn for this game: a 108-pixel-wide screen scaled up with a faint LCD grid, following the LightOS light or dark theme.

## Credits

Inspired by the arcade racers of the 1980s. Racer is an independent game: its name, cars, roads and sounds were all made for it. It is not affiliated with any car maker or game publisher.

## Privacy

No account, no tracking, no analytics, no ads, and no network access. The tool asks for no permissions beyond the vibration the SDK already includes. Your best score, car, settings and the stage you reached stay on the phone.

## License

MIT, see `LICENSE`.

## Build

This repo holds only the `tool/` module. Copy it into a checkout of [light-sdk](https://github.com/lightphone/light-sdk), replacing its `tool/`, then:

```sh
./gradlew :tool:testDebugUnitTest :tool:assembleRelease
```

The race is plain Kotlin stepped at a fixed 60 ticks a second. The unit tests include a bot that clears every stage with every car on the clock, and a scene sheet of every stage written to `build/art/`.

---

More tools for the Light Phone III: [lp3.sevgjan.dev](https://lp3.sevgjan.dev)
