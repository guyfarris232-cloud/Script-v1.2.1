# Script

Simple offline Bible reader for old Android (4.0+) e-ink devices. Plain framework Java, no dependencies.

- Text is read straight from `app/src/main/assets/<translation>/<book>.json` when a book is opened. Nothing is imported.
- Translations are listed in `app/src/main/assets/translations.json`. To add one (v2: Apocrypha, Persian), add a folder of book files and an entry there.
- Verse format: `[num, text, links?, note?]`. `num` 0 = heading, -1/-2 = psalm title or parallel passages.
  `links` = `[[start, end, "Book C:V"], ...]` (character range of quoted words), `note` = `["Book C:V", "text"]`.
- Reading is paged, never scrolled: each chapter is cut into fixed pages that fill the screen. Swipe left / tap the right edge = next page,
  swipe right / tap the left edge = previous (left-to-right; flip `LTR` in `ReaderActivity` for right-to-left in v2).
  Also: the `< Page` / `Page >` buttons, volume keys, page keys, d-pad. Past the last page it continues in the next chapter.
- Tap underlined words or `[ref]` for a cross-reference preview, then Go. Back returns to where you were.
- Chapter jumps: Menu > Previous/Next chapter or Chapters of this book.

## Fonts
- Bundled fonts live in `app/src/main/assets/fonts/` (.ttf/.otf). Drop more files there and they appear in the font list automatically.
  The default is a Styrene file; if a Regular/Book/Roman/Medium weight is bundled it is preferred over Black.
- Menu > Text, font and layout > Font: pick a font, or import a .ttf/.otf from storage (or via another app on newer Android).
  Imported fonts are copied into the app's private storage.
- Characters a font has no glyph for (web-subset fonts often lack quotes and brackets) are drawn with the system serif font.

## Display options (Menu or Aa)
- Plain text: no verse numbers, verses run together (line breaks only where the JSON has them).
- Verses: one per line or flowing. Headings and titles: on/off.
- Top bar and status bar: hide or show. Bottom buttons: all, or only Menu (swipe / tap edges / keys still turn pages).
- Margins: zero on all four sides, or normal. The three are independent. Menu always stays reachable.

## v1.1
- Defaults on first run: 25 sp, Styrene Black, plain text ON, verses flowing, headings ON, top/status bar hidden, bottom buttons all, normal margins.
  (Settings already saved on a device are kept.)
- Each book shows a descriptive title at the top of chapter 1 (`Titles.java`, English / Arabic / Persian). It follows the "Headings and titles" switch.
  There are no "Chapter N" titles; section headings from the text (e.g. "Ruth and Naomi Come to Bethlehem") are unchanged.
- Translations added: ESV, OEB (44 books only), OPV and OPCB (Persian), AVD (Arabic). `lang` in `translations.json` ("fa", "ar") makes a translation right-to-left:
  text direction RTL, page turns reversed (swipe right / tap left edge = forward, `< Page` = forward), and the B Nazanin font (separate font setting for Persian/Arabic).
- Translation button / menu now opens a list instead of cycling.

## v1.2
- **M'Cheyne plan** (main screen): month -> day -> the day's four readings; "Today" button, previous/next day. Tap a reading to open it in the Bible reader.
- **Apocrypha / Fathers** (main screen): browsed group -> author -> work -> part, read in the normal reader (paragraphs on separate lines, chapter titles as headings).
  Groups: *New Testament Apocrypha* (Epistle of Barnabas, 1 & 2 Clement, Clementine Homilies and Recognitions, the two Epistles on Virginity)
  and *Church Fathers (Patristica)* (everything else, 943 files in all). No file in aaa.zip is an Old Testament apocryphal book,
  so there is no OT Apocrypha group yet; add the files + an entry in `assets/library/index.json` (generator logic: `OT_APOCRYPHA_AUTHORS`) and it appears automatically.
- With a Persian or Arabic translation selected, book names (main screen, chapter picker, reader title/menu) and the OT/NT headings are shown in that language,
  as well as the descriptive book titles.
