# VibeToon: what's new in 0.4.8–0.5.3 (plus the 0.5.4 fix)

This is a combined changelog since the last public release, v0.4.7. Per-version details, with the causes behind each fix, are in `docs/CHANGELOG_RU.md` (Russian).

> **Before installing or updating:**
> - Save important projects as `.tsproj` files (Export project).
> - Make a manual settings backup (Settings → Backup → Manual Backup).
>
> Keep both copies **outside the app**, for example in Downloads or in cloud storage. Install the new version over the old one; do not uninstall the old version first.

## Playback (Play)

- **Smooth Play for frame-by-frame animation and symbols (0.5.0).** Playback could drop to about 5 FPS. This is fixed.
  - **Frame-by-frame animation:** each drawing in the Play range is now uploaded to its own GPU texture once (the Play texture cache). Before, it was re-uploaded on every frame.
  - **Symbols:** symbol forms are captured as drafts during Play. Capturing them no longer resets the editor caches, and the form queue has no duplicates.
- **"Playback resolution" setting (0.5.0–0.5.2):** Settings → General → Off / Auto (default) / 75% / 50%.
  - During Play, frames are drawn into a smaller buffer and the GPU scales them up to the screen.
  - Auto lowers quality only when Play really falls behind. It behaves the same on 60, 90, 120 and 144 Hz screens.
  - A 37.5% step was added for long frame-by-frame animation on 4 GB devices such as the Redmi Pad SE.
  - **Pause, drawing and MP4/GIF/PNG export always run at 100%.** The renderer itself enforces this.
- **Play at 24 FPS and below (0.4.8):** short 1–3-frame drawings are no longer skipped and no longer stutter.

## Onion skin

- **Onion skin desync during Play is fixed (0.5.2).** Ghosts used to lag behind or jump ahead, and the current drawing could disappear. Ghosts are now computed together with the frame and reuse textures that are already loaded. The current drawing always has priority.
- **"Light during Play: 1 drawing before and after" (0.5.2):** on by default. When paused, the onion skin shows the full number of drawings you set.
- **"Ghosts: Colored / No color (semi-transparent)" (0.5.3):** with No color, neighbouring drawings keep their own colors and are only shown semi-transparent.

## Tools

- **Interactive Color Picker droplet (0.5.2), like in ibisPaint.**
  - A droplet appears above your finger. It shows the color under its tip and has an arrow pointing at the sampled spot.
  - The color updates live and is picked when you lift your finger.
  - It works on the canvas (sampling the rendered frame with all layers) and in the reference window.
  - Touching with a second finger cancels the pick.
- **Reference window (0.5.2).**
  - Resize it freely by any edge or either bottom corner.
  - Pan, zoom (0.25×–16×) and rotate the image inside the window.
  - "Reset view" puts the image back in place.
  - The eyedropper can pick colors from the reference.
- **Forced brush taper (0.4.8).**
  - Stroke ends taper automatically when you draw with a finger, a mouse or a stylus without pressure.
  - Modes: Off / No pressure / Always.
  - You can adjust the taper length and the width and opacity at the stroke ends. The taper can also be turned on for an individual brush.
- **Drawing groups on the timeline (0.4.8).**
  - Long-press to select several drawings (frames).
  - Drag the selection together or duplicate it with "Duplicate group".
  - "Group length: − / +" changes the length of every selected drawing at once (1–48 frames).
  - Each action is a single Undo step.
- **Smoother lines and stabilizer (0.4.8).**
  - The brush cursor no longer redraws the whole screen.
  - Stabilizer levels 6–10 respond from the first touch.
  - Vector shapes follow the finger without delay.

## Interface

- **"Layer name" dialog (0.5.3):** the field is focused and the old name is fully selected, so you can type over it.
- **Top trash button (0.4.9):** one tap deletes the selected audio track or bone, and Undo restores it. Layers bound to a deleted bone are unbound cleanly.
- **Audio in the layer list (0.4.8–0.4.9):** a Sound section under the layers lets you mute, shift and delete tracks.
- **Easing curve cycles up to 99 (0.4.8):** the limit was 16. This applies to the Repeat, Ping-pong and Offset modes.
- **"My curves" are no longer lost (0.4.9):** the editor caps curves at 64 points, so every saved curve can be read back.

## Fixes

- **Merging layers that contain a symbol (0.5.4).**
  - **Problem:** a flat merge with a symbol instance or a frame-by-frame layer silently destroyed the symbol's inner animation and every drawing except the current one. The symbol could also vanish from the merged result.
  - **Fix:** a "Merging with a symbol" dialog now offers four options:
    - "Combine into a group": the animation is kept.
    - "Create a shared symbol": the animation is kept.
    - "Bake the frame into a new layer": the source layers are hidden but not changed.
    - "Merge and lose the animation": Undo restores the layers.
  - When the frame is baked, the symbol is captured in its correct form for the current frame.
- **Liquify + Undo in frame-by-frame animation (0.5.3).**
  - **Problem:** after inserting a frame and making several strokes, Liquify showed the first frame, and Undo left square marks.
  - **Fix:** Liquify now edits the drawing of the current frame, and Undo/Redo restore exactly what changed. Strokes on large drawings are also lighter.
- **White square "steps" instead of a brush stroke (0.5.1).** This appeared on some mobile GPU drivers. The layer copy is now made with a shader and verified, so the layer is never corrupted.
- **".tsproj Import failed / Format not recognized" (0.5.1).** Projects that a messenger, an email app or a file manager wrapped in a ZIP now import. Empty or corrupted files get clear hints.
- **Stroke offset from the pen (0.4.9).** On layers bent by Warp, Mesh, Perspective or Bones, the stroke landed away from the pen. The point under the pen now maps to the correct layer pixel.
- **Short drawings skipped in Play (0.4.8).** At 24 FPS and below, 1–3-frame drawings were skipped. This is fixed.

## Localization, tutorials and docs

- **Full Japanese (日本語, 0.4.8).** All interface strings (now 3100+) and all tutorials are translated, using standard 2D animation terms. Interface languages: Russian, English, Simplified Chinese, Japanese.
- **Tutorials.**
  - The "Transform hierarchy" tutorial now has 7 steps.
  - New steps cover the new features: eyedropper, onion skin during Play, reference window, forced taper, drawing groups, Playback resolution, audio in the layer list and deleting bones.
  - New hint: "To combine parts with symbols without losing animation, use a Layer Group or the parenting Hierarchy instead of a flat layer merge."
- **Device requirements (0.5.3).**
  - **Minimum:** Android 10, 4 GB RAM, OpenGL ES 3.0.
  - **Recommended:** Android 13–14+, 6–8 GB RAM or more.
  - Details are in the release notes.
- **Automated tests:** more than 2250 tests (behaviour unit tests and wiring checks) run in CI on every build.
- **License.**
  - `LICENSE` contains the "VibeToon Joint License 1.0". It covers the mobile app and the Windows port; the authors are hochykvasik and wsplrt.
  - `THIRD_PARTY_NOTICES.txt` lists the third-party components and their licenses. A copy is included in the APK.

## Known limitations

- The build is signed with a debug key. It is meant for manual installation, not for Google Play.
- Versions 0.5.x have been verified by code review and automated tests. They still need to be checked on real devices (Redmi Pad SE, Redmi K60 Ultra).
- On weaker devices, use Playback resolution 75% / 50% / Auto and "Light during Play".

> **Reminder:** before installing, save your projects as `.tsproj` and make a manual settings backup outside the app.
