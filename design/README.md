# spotQuest design decisions

## App icon (final)
E6e with checker pattern 4: gold background, thick C, red needle, three rows of seven checks.
`icon/build_icon.py` generates every file in `icon/res` and `icon/svg`.

## Opening screen (final)
Dark and Light only, following the phone's theme. The all-gold version was rejected.

- Android's built-in splash screen (minSdk 31), animated vector icon, no branding image.
- Background: dark `#18122B`, light `#F1EEF9`. Gold coin 192 dp across.
- Plays once, 900 ms total. Never hold the app back to finish it.
- 0-520 ms: the C sweeps clockwise from its lower right end.
- 0-600 ms: the needle turns from -290 to +16 degrees, then -7 at 760 ms, then rests at 900 ms.
- 470-785 ms: the seven checker columns appear one by one, 45 ms apart.

`opening-screen/*.html` holds the approved drawings and motion curves (looped for viewing).

## To do in Phase 2
Replace the old compass coin in the storyboard screens with the final icon.

## Themes

`themes/palettes.py` draws the elimination rounds for the Retro and Modern dials. Standard is approved.
