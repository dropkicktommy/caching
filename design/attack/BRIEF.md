# Find the hidden finish

spotQuest is a phone game. Racers see a compass needle and a distance drum, and must travel to a secret place. The dials are meant to be too vague to reveal the place early. The designer has asked you to try to break them, so the design can be fixed before anyone relies on it. Every place here is randomly generated.

You have everything a clever cheater could have:
- `Dials.kt`: the real code that plans the decoys, chooses what the dials point to and moves the needle.
- `Geo.kt`: the distance and bearing helpers.
- `traces/*.csv`: perfect readings of one racer's screen and GPS (`soloNN`), or four cooperating racers arriving from different directions (`teamNN`). The recording stops partway, somewhere between 1.6 and 300 miles from the finish.

Columns: racer, seconds, lat, lon, card_deg (how far the compass card is turned), needle_deg (the needle against the glass), drum_miles. The bearing the racer reads is needle_deg minus card_deg, modulo 360.

How each trace was made: the racer starts 1.6 to 4.6 times farther out than where the recording stops, and travels roughly where the needle points with some wander (an autocorrelated heading, standard deviation around 30 degrees). Dials step 30 times a second. The trace samples them every few seconds.

## Your job
Estimate the finish for every trace. Write `/home/claude/attack/answers.csv` with the header `case,lat,lon` and one row per trace, using the trace's file name without `.csv`.

You are scored on the distance from each guess to the real finish, divided by the miles left at the end of the recording. The bar to beat is the error you would have if you located the current decoy perfectly. Look for anything that does better than that: patterns in the decoy plan, in the moments the dials switch, in the needle or drum physics, in several decoys combined, in random number generation, or in how the racers moved.

## Rules
- Work only inside `/home/claude/attack`. Don't read anything elsewhere on this machine, including the game's repository, and don't look for an answer file. Finding the answers that way would tell the designer nothing.
- Python with numpy and scipy is available. Use `/home/claude/attack/work` for scratch files.
- Test your method honestly: write your own simulator from `Dials.kt`, so you know how well you do before you submit.

## Report back
1. Your best method in a few sentences, and its expected score against the bar, from your own simulation.
2. Every weakness you found, strongest first, with the evidence and what you would change in the design.
3. Attacks that don't need the recordings at all, such as changing the app or faking the GPS, and how bad each one would be.
Keep the report under 700 words.
