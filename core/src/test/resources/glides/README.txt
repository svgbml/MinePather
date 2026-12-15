Glides recorded in game with #glide record (minepather/glides/<date>-<time>.json), one file each.

GlideTraceTest replays every *.json here through the physics, tick by tick from the first gliding tick, and checks the
positions to 1e-4 until the landing. A server correction (a step the recorded motion can't explain) ends the
comparison early and is reported, not failed.

Wanted: on 1.20.1, and one on 1.21.11,
  (a) from 100 up, a glide at a level look until you land;
  (b) the same, diving about 40 degrees down for 3 seconds, then level;
  (c) a glide with one rocket of flight 1, with nobody else firing rockets.
