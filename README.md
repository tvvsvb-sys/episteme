<div align="center">

<img src="branding/app-icon/png/branding/icon-128.png" height="72" width="72" alt="App icon"/>

# Episteme Writing

**A PDF reader for working through books with a pen.**

[**Download for Android**](https://github.com/tvvsvb-sys/episteme/releases/latest)

</div>

> This is a fork of [Episteme Reader](https://github.com/Aryan-Raj3112/episteme), a document and e-book reader.
> It is a separate project: please report problems with this version here, not to the original.

## What this fork adds

**Writing**
- The pen writes the moment it touches the page. There is no edit mode to switch on.
- A resting palm does not draw, scroll or turn pages.
- A floating pen tray with nine pens and highlighters, favourites, undo and redo. It docks to any edge or folds away.
- Thickness and colour have their own button in the tray.
- Light, normal or firm pen pressure.
- Hold the pen still after drawing a rough shape to make it exact.
- Erase part of a stroke, a whole stroke, or only highlighter.
- Writing sounds that follow the speed of the pen and the media volume.

**Paper**
- PDFs open on textured paper instead of plain white, and pictures keep their own colours.
- Ten surfaces, twelve colours and ready-made papers.
- Texture strength from 0 to 200%, or the page exactly as printed.

**Reading**
- A zoom lock that keeps zoom and position while pages still turn.
- Floating bars that leave more of the page in view.
- A calmer look for home, library, search and settings, in light and dark.

## From the original app

Opens PDF, EPUB, MOBI/AZW3, FB2, DOCX, ODT, TXT, Markdown, HTML and comic archives. Bookmarks, highlights, text notes, text to speech, folder sync, reading themes and your own fonts are all still here.

## Installing

1. Download the APK from [Releases](https://github.com/tvvsvb-sys/episteme/releases/latest) on an Android phone or tablet (Android 8 or later, 64-bit ARM).
2. Open it, and allow your browser or file manager to install apps when Android asks.

It installs beside the original Episteme and does not touch its library.

The writing features are for Android. The desktop and iOS code is in this repository, but it does not have them.

## Building

```bash
git clone https://github.com/tvvsvb-sys/episteme.git
cd episteme
./gradlew :app:assembleOssTrial
```

The APK is written to `app/build/outputs/renamed-apk/ossTrial/`.

## Licence

GNU Affero General Public License v3.0 only, like the original. See [LICENSE](LICENSE).

The interface uses the [Figtree](https://github.com/erikdkennedy/figtree) font under the SIL Open Font License 1.1.
