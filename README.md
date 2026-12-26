# Gallery

Every photo and video on the phone, ordered by **when it arrived** — not when it was
shot. Built for the Moto G86 5G (Android 16).

## Why

Stock galleries sort on `DATE_TAKEN`, the capture time baked into the file. So a picture
a friend sends you, a meme you save, or a folder you copy off an old phone does not turn
up where you just put it — it gets filed back at whenever it was originally taken, months
or years down the timeline, and you go hunting for the thing you acquired thirty seconds
ago.

Gallery sorts on `DATE_ADDED` instead: the moment the file first appeared on this phone.
A photo shot in 2019 and received today sits at the top, under **Today**, where you
expect it.

## Using it

The timeline is the whole app. Newest arrival first, split by the day it arrived.

- **Tap** a picture to open it full screen; swipe between them, pinch or double-tap to
  zoom. Videos play in place.
- **Long-press** to start selecting. The bar at the top then shares or deletes the lot —
  deletion goes through Android's own confirmation dialog.
- **Chips** narrow the timeline: photos or videos, and where things came from — Camera,
  WhatsApp, Screenshots, Downloads. The source list is built from what is actually on the
  phone, commonest first.
- **Search** matches filenames and dates, so `september`, `2026-09` and `IMG_2024` all
  work.
- The **ⓘ** button shows **Added** and **Taken** on adjacent lines, with the gap spelled
  out — "Reached this phone 7 months after it was taken." That is the app's whole premise,
  visible on one screen.

Anything that lands on the phone while Gallery is open — a screenshot, a download, a
picture arriving in a chat — appears at the top on its own. There is nothing to refresh.

## How it works

**The query.** Two cursors, `MediaStore.Images` and `MediaStore.Video`, each sorted
`date_added DESC, _id DESC`, merged in memory. Two collection queries rather than one
`MediaStore.Files` query over `media_type IN (1, 3)`, because Android 14's partial photo
access is scoped to the visual-media collections and a `Files` query is not guaranteed to
respect it.

The `_id` tiebreak matters: `DATE_ADDED` has one-second resolution, so forty pictures
copied across in the same second share a sort key, and without a second term the
provider's arbitrary order leaks through and the grid reshuffles between refreshes. Row
ids climb with insertion, which restores the intended order.

`DATE_ADDED` and `DATE_MODIFIED` are in **seconds**; `DATE_TAKEN` is in **milliseconds**.
The conversion happens once, at the model boundary. Rows with no `date_added` fall back to
`date_modified` rather than piling up at the bottom of time.

**Thumbnails** go through `ContentResolver.loadThumbnail`, which reads MediaStore's own
thumbnail cache, treats video like stills, and — unlike `BitmapFactory` — applies EXIF
orientation. Four decodes run at a time; without that cap a hard fling queues a request
per cell it flew past and the grid stutters for seconds after your finger leaves it. Each
request is tied to its cell's coroutine, so scrolling past one cancels it inside
MediaProvider rather than decoding it for nobody.

**Permissions** are the scoped ones — `READ_MEDIA_IMAGES` and `READ_MEDIA_VIDEO`, no
all-files access. If you grant only "Select photos", the app says so in a banner and
offers to reopen the picker, because otherwise a near-empty timeline just looks broken.

## The one caveat

`DATE_ADDED` is set when MediaStore first indexes a file, so it survives as long as the
media database does. After a factory reset, a restore, or clearing Media Storage's data,
everything is re-indexed at once and the whole timeline collapses into a single day.
Nothing can recover the real arrival times at that point — it is inherent to sorting this
way, not a bug.

Files copied on with `adb push` also stay invisible until something scans them: the row
exists but is marked `is_pending`, and pending rows are hidden from apps by design. Either
let the scanner catch up or force it:

```bash
adb shell content call --uri content://media/external --method scan_file \
  --arg /storage/emulated/0/DCIM/Camera/whatever.jpg
```

## Building

```bash
export JAVA_HOME=/home/davide/.jdks/temurin-17
export PATH="$JAVA_HOME/bin:/home/davide/Android/Sdk/platform-tools:$PATH"
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Kotlin and Compose, no third-party libraries beyond Media3 for video playback.
minSdk 29 — the floor for `loadThumbnail`, `VOLUME_EXTERNAL`, `RELATIVE_PATH` and
`DURATION`, all of which this leans on.
