# Third-party material

FreeSail's own code is MIT-licensed (see LICENSE). These files are not covered
by that licence and stay under their owners' terms:

- `tv-app/app/src/main/res/font/space_grotesk.ttf`, `inter.ttf`: Space Grotesk and
  Inter, SIL Open Font License 1.1 (texts in `tv-app/licenses/`).
- `backend/supabase/seed-images/`: icons and TV banners of the seed apps (Jellyfin,
  Moonlight, TV Bro, Nova Video Player, Lemuroid), extracted from their published
  APKs. They belong to those projects and are used only to identify their apps.
- `io.nayuki:qrcodegen` (TV app dependency, draws the "Post an app" QR code): MIT License,
  Copyright (c) Project Nayuki.
- Android build tools fetched by `worker/Dockerfile` at build time (not stored in
  this repository): Google's Android SDK licence.
