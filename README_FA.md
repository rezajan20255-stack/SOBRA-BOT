# SOBRA BOT 2.0 — Card Tracker prototype

## What changed
- ImageReader listener processes incoming screen frames instead of polling an empty reader.
- Manual start/stop floating button.
- Board sampling for 18/24/30 card counts.
- Per-cell perceptual hash memory and green outline overlay for candidate pairs.
- Java/Kotlin JVM target both set to 17.

## Important limitations
This is a prototype, not a verified finished solver. The board crop and grid coordinates are estimated from the submitted 18-card video. The 24/30 layouts are generic estimates and must be calibrated against real screenshots. Simple perceptual hashes can confuse visually similar cards and may miss the same card if scaling/animation differs. It does not click cards. Test in a low-stakes game first. It saves periodic diagnostic frames in app-specific external storage under Pictures/SOBRA-BOT/Frames.

## Build
Upload the contents of this folder to the root of the SOBRA-BOT repository (not the enclosing folder), commit, then use Actions. Download the generated artifact.
