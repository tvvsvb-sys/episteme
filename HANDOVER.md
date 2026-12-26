# Handover: Episteme Writing

Written 26 December 2026. Start here, then read `WRITING_REDESIGN.md` (the approved design: look, motion, what must not happen). Open other files only when a job needs them.

## What this is
A fork of Episteme (Android PDF and e-book reader, Kotlin, Compose) being turned into a **notes app and PDF reader** for doing exercises in PDF books with an S Pen. Tablet in landscape first, phone second. It should work like Samsung Notes and look and move as softly as Apple Notes, with original artwork.

- Work only in this fork. Send nothing to the original project.
- Main branch for this work: `claude/writing-redesign`. `main` is the untouched original.
- Mockup, private to the owner: https://claude.ai/artifact/Ly6K68JFaX65uCK49FqG3M (artboards "Writing screen" and "Home and library"). Its source is in the artifact's `project/*.dc.html` files. **The app must look like this mockup.**

## Do these first: problems the owner found in test 2c
Test 2c is the current app. It opens PDFs on the owner's phone (screenshot seen). None of these is fixed yet. "Known" was checked in the code; "Idea" was not.

1. **Pen size cannot be changed.**
   - Known: the slider is `ThicknessSlider` in `pdf/writing/WritingPanels.kt`, drawn by `WritingSlider` in `WritingControls.kt`. The panel opens by tapping the chosen pen a second time.
   - Idea: the panel does not open, it is too hidden, or the slider's touches are taken by the drag handling or the reader's touch guard (`PdfPenInputGestures.kt`). Reproduce first. Make size reachable without a hidden second tap.
2. **No writing sounds.**
   - Known: the calls are connected (`PdfDrawingState.onStrokeMove` to `PdfWritingSounds` to `PenSoundPlayer`). The player is silent in the phone's silent and vibrate modes, follows media volume, and gives up quietly after repeated failures. It has never been heard on a device.
   - Do: ask whether the phone was on silent or vibrate, log failures, and test on a device. Wanted sound: exactly the mockup's (`snd` in its source). The owner rejected the earlier versions.
3. **Paper texture is missing.** The owner wants the normal paper texture on the page.
   - Known: PDFs open with no theme, so plain white. The papers exist (10 surfaces, 12 colours, 12 presets in `ReaderPaperModels.kt`) but only in the old theme menu (palette icon).
   - Do: show paper texture on PDF pages by default, clearly visible (the owner's screen has reflections), with the strength slider from 0 to 200% and the Paper panel.
4. **The font is not the one in the pictures.**
   - Known cause: the pictures used the **Figtree** font, loaded only by the picture tests. The app never bundled it, so it uses the system font.
   - Do: bundle Figtree (OFL licence, add it to the licences) and set it in `ui/theme/Type.kt` and `EpistemeDesign.kt`. Keep the reader's own app-font choice working.
5. **The lock icon does not lock zoom.**
   - Known: it is the original app's scroll lock (`isScrollLocked`), which still allows zooming on purpose.
   - Do: replace it with the mockup's zoom lock, which freezes zoom and position while the pen writes and pages still turn.
6. **"These bars are not fixed."** The screenshot shows the top bar, tabs, pen tray and bottom bar in scrolling view on a phone.
   - Likely meaning: the top and bottom bars still have the old look and do not match the mockup. The other reading is that they move or do not stay in place. **Ask which one before changing them.**
   - Seen in the screenshot: together the bars cover much of a phone screen, and the tray covers the page.

## Then finish
| Part | State |
| --- | --- |
| Full screen that enlarges the page, natural zoom, zoom lock, automatic two pages | Unfinished, not compiled: `claude/redesign-tray` (367de72), zoom maths in `pdf/view/` |
| Page templates, "Add page" and "Paper" panels, 0 to 200% texture | Unfinished, not compiled: `claude/redesign-pages-2` (23831d2) |
| Ruler, tape that hides answers, lasso in page views | Unfinished, not compiled: `claude/redesign-tools` (887670d) |
| Bold word starts for PDFs only (Light to Extra strong, amount per word, off by default) | Not started. The owner's Thorium fork has the method in `pdfBoldFixation.ts` |
| Tags, Folders, Listen, Catalogs, fonts, account menu, dialogs | New colours only |
| Windows version of the design | Later, after the tablet |

The three unfinished branches start from commit 0e2de14 or earlier. Merge `claude/writing-redesign` into each before going on, and review them: they were stopped midway.

Later ideas the owner accepted: zoom box for small answers, straightening handwriting, handwriting to text.
**Not wanted:** maths solving, audio recording, any dictionary, extra EPUB fonts, changing the owner's handwriting style.

## Done and in test 2c
- The palm no longer turns pages or deletes ink, and the pen writes without an edit mode. The owner tested this fix and said it works well.
- Pen tray, nine pens and highlighters, favourites, pressure (light, normal, firm), hold to make a shape, partial eraser, writing sounds (see problem 2).
- Home, library, search and settings in the new look. Listen and Catalogs moved into Settings, as the owner agreed.

## The crash in 2b, and the rule it leaves
Shrinking the app (R8, `isMinifyEnabled`) damaged `PdfViewerScreenKt.PdfViewerScreenContent`: Android stopped with a `VerifyError` when a PDF was opened. Unit tests cannot see this. Shrinking is now off for the `trial` build in `app/build.gradle.kts`. The real fix is probably to split that huge function, or keep it away from R8. The `release` build still shrinks and very likely has the same crash.

**Never send an app before opening a PDF in it on a device or emulator.**

## Owner's wishes on working
- Plain, simple language and short messages. Send pictures of the interface as work goes on.
- Tokens run out quickly. Use no or few helper agents, one at a time, with a cheaper model for simple jobs. Do not poll slow jobs.
- Use the prompt-rewriter skill at the start of a new task and after a misunderstanding.
- Motion: soft, no bounce, always interruptible, never delaying ink. Details in `WRITING_REDESIGN.md`.
- Say plainly what was not tested. Do not call a build final before the owner has approved it.

## Building
A new cloud session starts without these tools. Choose the environment **"Episteme and Landed"**, because it allows dl.google.com.

1. Android command-line tools into `/opt/android-sdk`, then `sdkmanager "platform-tools" "platforms;android-37.0" "build-tools;36.0.0" "ndk;28.2.13676358" "cmake;3.22.1"`. Set `ANDROID_HOME`, and put `sdk.dir=/opt/android-sdk` in `local.properties` (ignored by git). Rust installs itself from `rust/office-oxide-bridge/rust-toolchain.toml`.
2. Maven Central refuses this kind of machine (HTTP 429). In `~/.gradle/init.d/central.gradle`:
   ```groovy
   def fix = { r -> if (r instanceof org.gradle.api.artifacts.repositories.MavenArtifactRepository && r.url.toString().contains('repo.maven.apache.org')) r.url = uri('https://maven-central.storage-download.googleapis.com/maven2/') }
   beforeSettings { s -> s.pluginManagement.repositories.all(fix); s.dependencyResolutionManagement.repositories.all(fix) }
   allprojects { tasks.withType(Test).configureEach { systemProperty 'robolectric.dependency.repo.url', 'https://maven-central.storage-download.googleapis.com/maven2'; systemProperty 'robolectric.dependency.repo.id', 'central-mirror' } }
   ```
3. Memory, in `~/.gradle/gradle.properties`: `kotlin.daemon.jvmargs=-Xmx4096M -XX:MaxMetaspaceSize=1024m` and `org.gradle.workers.max=3`. Run one Gradle job at a time, and never tests together with an app build.
4. App for the owner: `./gradlew :app:assembleOssTrial -Pandroid.injected.build.abi=arm64-v8a -Pandroid.injected.testOnly=false`. The file is in `app/build/outputs/renamed-apk/ossTrial/`. Check that it is new and not the previous one.
5. Tests: `./gradlew :app:testOssDebugUnitTest -Pandroid.injected.build.abi=arm64-v8a`. One failure is expected: `AppLanguageOptionsTest > pro manifest…` reads a file that is not in the public code. The last full run, before the 2c changes, was 1,675 tests with only that failure.

**Signing: important.** Test apps are signed with the debug key of the machine that built them (`~/.android/debug.keystore`). A new session makes a new key, and the next app will then **not install over 2c**. The owner would have to uninstall, which deletes the notes inside the test app. Before the next build, ask the owner to export any notes they want to keep, and agree on one lasting key that is **not** stored in this public repository.

**Emulator:** there is no hardware acceleration here. `ANDROID_I_WANT_MY_TCG=yes emulator -accel off -no-window` with the image `system-images;android-34;google_apis;x86_64` works and runs the arm64 app, but starting took about 20 minutes. Right after it starts, run `adb shell settings put global watchdog_timeout_millis 900000`, or it restarts itself. The owner's phone is far quicker.

Trial builds show a white screen with the error and a "Copy details" button if they stop (`app/src/trial/`).
