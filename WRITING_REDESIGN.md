# Writing redesign (PDF reader, Android)

Approved by the owner on 26 December 2026, from a clickable mockup. Behaviour follows Samsung Notes; look and motion are as calm and soft as Apple Notes, with original artwork.

## Why
The reader is used to do exercises in PDF books with an S Pen on a Samsung tablet, mostly in landscape. Phones are second. Writing features only: no maths solving, no audio recording.

## What the reader sees
- **Writing first.** The pen writes the moment it touches a page, with no annotation mode to turn on. The palm never draws, turns, scrolls or zooms. Ink appears at once and is never animated or lost.
- **Tray.** Floating, with lifelike pens showing their colour and tip width: ballpoint, fountain, brush, pencil, flat and round highlighter, eraser, lasso, then saved favourites, undo and redo. Gel, calligraphy and marker are one tap away. The chosen pen rises. Tapping it again opens colour, thickness and opacity. The tray docks to any edge, folds into a round pen button, and moves aside softly while writing near it.
- **Two-page view.** Landscape on a tablet uses two pages side by side automatically; portrait and phones use one. A choice made by the reader wins over this.
- **Full screen.** The page or spread grows smoothly until it fills the screen, then stays still. Only a pen button, a leave button, the zoom lock and faint page arrows at the sides remain. One finger or a resting hand moves nothing. Two fingers turn pages, zoom and move.
- **Zoom.** Pinch keeps the point between the fingers under the fingers. A zoom lock freezes zoom and position while writing and page turns still work. Tapping the percentage fits the page.
- **Paper.** Surface and colour are chosen separately, with ready-made papers and a texture strength slider that goes softer and stronger. Ruled, grid, dotted and Cornell lines are for blank and answer pages.
- **Hold for a shape.** Holding the pen still at the end of a rough shape makes it exact. One undo returns the hand-drawn stroke.
- **Eraser.** Part of a stroke, whole stroke, or highlighter only.
- **Sounds.** The mockup's sounds, following writing speed, with an on/off switch and volume.
- **Pressure.** Light, normal or firm.

## Must not happen
Bounce, wobble or squash; blank frames, flashes or page jumps; stretched or overlapping text; things appearing from size zero or moving for decoration; any delay to ink; waiting for an animation; animated undo or redo; lost or changed old annotations.

## Motion
Springs use `dampingRatio = 1f`. Everything can be interrupted and has an exact way back.

| Movement | Value |
| --- | --- |
| Pen rise | stiffness 1100 |
| Tray, zoom, pan, edge return | stiffness 420 |
| Page turn | stiffness 115, or 900 when the pen lands |
| Popover | open 220 ms, close 160 ms, scale 0.35 to 1 from its button |
| Tray fold, full screen, answer page | 320 ms |
| Press | 130 ms, scale 0.97 |
| Tray while writing | to 32% in 120 ms; within 110 dp of the pen it moves 34 dp aside and hides; back 700 ms after lifting, over 280 ms |

Timed movements ease with cubic-bezier (0.23, 1, 0.32, 1). When Android's animations are off, changes are instant.

## Look
| Token | Light | Dark |
| --- | --- | --- |
| Desk | #D9E2DC to #C5D1CA | #1E2522 to #111513 |
| Panel | #FDFFFD at 90% | #343D38 at 93% |
| Text and icons | #121B16 | #F3F8F4 |
| Secondary | #3D4C44 | #C3D0C9 |
| Accent | #0B5F43 | #8FE3BC |
| On accent | #FFFFFF | #0A2A1D |

Buttons 48 dp, top panels 56 dp, tray 68 dp (two rows on small screens), pen button 56 dp. Corners: panels and tray 28, popovers 24, tool highlight 15, buttons 14, paper previews 12, pages 10. No blur behind panels. Text 17/600 title, 16/600 headings, 15/500 body in the app's own font. Every control has a label for screen readers.

## Approaches considered
1. **New writing layer over the existing reader (chosen).** Rendering, storage, sync, export and text tools stay; the tray, panels, full screen and zoom are replaced. Old annotations stay safe.
2. Restyling the current dock: less work, but its layout cannot give the approved behaviour.
3. A new separate writing screen: cleanest code, but it would duplicate search, tabs, export and saving.

## Order
1. Tray, panels and sounds. 2. Pressure, pens, shapes and eraser in the gesture code. 3. Full screen, zoom and lock, automatic two pages. 4. Paper panel and answer space. Each stage is built, tested and sent as a test app.
Later: zoom box for small answers, straightening handwriting, handwriting to text.
