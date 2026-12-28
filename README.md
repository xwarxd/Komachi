<p align="center">
  <img src="./.github/assets/komachi.png" alt="Komachi logo" width="110">
</p>

# Komachi

A manga, webtoon and comic reader for Android that can translate pages for you.

Komachi is a fork of [Mihon](https://github.com/mihonapp/mihon). It keeps everything Mihon does, and adds a translator that works right inside the reader. It finds the speech bubbles on your phone and writes the translation in their place, so you can read chapters that nobody has translated yet. You can also split your library into separate galleries, and scrolling through long webtoons is smoother.

<p align="center">
  <img src="./.github/assets/screenshots/library.png" alt="Manga gallery" width="200">
  <img src="./.github/assets/screenshots/webtoons.png" alt="Webtoon gallery" width="200">
  <img src="./.github/assets/screenshots/translate.png" alt="A translated page in the translator" width="200">
  <img src="./.github/assets/screenshots/history.png" alt="Reading history" width="200">
</p>

<p align="center"><em>The titles, covers and pages in these pictures are samples made for this page.</em></p>

## What Komachi adds

**Translate chapters**
- Finds the speech bubbles on your phone and writes the translation inside them.
- Translates automatically with your own Gemini key, or through any AI chat you like.
- Lets you fix the text, font, size and colour of each bubble.
- Switches between the original and the translated pages while you read.
- Also translates your own images, ZIP and CBZ files, and saves the result.

**Galleries**
- Split your library into separate galleries, such as Manga, Webtoon and Comic.
- Give each gallery its own reading mode.
- Galleries are included in your backups.

**Reader**
- Spots webtoons and opens them as a long strip.
- Swipe left or right to change chapter.
- Separate side padding for portrait and landscape.
- Faster, smoother scrolling in long strips.
- You can turn off tap to open the menu and use a long tap instead.

**History and updates**
- Split your history by reading mode, source or gallery.
- New chapters of the same series are shown together as a range.

Everything else in Mihon is still here, including trackers, categories, downloads, themes and backups.

## Install

Download an APK from the [latest release](https://github.com/xwarxd/Komachi/releases/latest) and open it on your phone (Android 8 or newer).

- **arm64-v8a** is right for almost every phone. Translation only works with this version or the universal one.
- **universal** works on every device, but it is a larger download.

## Moving from Mihon

In Mihon, create a backup from **Settings > Data and storage**. Then restore that file in the same place in Komachi.

## Ideas and requests

Would you like a new feature, or did something not work? Feel free to [tell me here](https://github.com/xwarxd/Komachi/issues/new). You do not need to be technical, just describe what you would like. All ideas are welcome, big or small, and I reply quickly. Please do not send Komachi problems to the Mihon team, as they do not make or support this app.

## Credits

Komachi is built on [Mihon](https://github.com/mihonapp/mihon), and most of the work is theirs. Thank you to all its contributors.

The translator uses bubble detection models by [ogkalu](https://huggingface.co/ogkalu/comic-speech-bubble-detector-yolov8m) (Apache 2.0) and [kitsumed](https://huggingface.co/kitsumed/yolov8m_seg-speech-bubble) (GPL 3.0), and code from [Manga Bubble Translator](https://github.com/xwarxd/manga-bubble-translator) (AGPL 3.0).

Komachi does not host any content, and its developers have no connection to the content providers.

Licence: [Apache 2.0](LICENSE) for Mihon and the changes to it. The translator parts keep the licences listed above.
