# Sonable

Offline reader that reads books and documents aloud with natural on-device voices (sherpa-onnx).
Reading never uses the network. The only network use is the optional one-time download of the
Supertonic HD voices.

## Voices
| Pack | Voices | Where | Size |
|---|---|---|---|
| Kitten Micro v0.8 (Apache 2.0) | 8: Kitten F1-F4, M1-M4 (F1 and M1 are the defaults) | Built in | ~45 MB |
| Supertonic 3 (OpenRAIL-M) | 10: Supertonic F1-F5, M1-M5, 44 kHz | In-app download (Voices > Supertonic HD > Get) | ~120 MB download |

Sentences of a paragraph are spoken together (up to ~220 characters) so intonation flows across them.
Before speaking, text is rewritten the way it is said: money ($45.99, ₹1,250), years and decades
(1998, the '80s), times (7:30 PM), decimals, units, Roman numerals (Chapter IV, Henry VIII),
abbreviations (Mr., Dr., St., etc., e.g.), hyphenated words, SHOUTED words, and web links.

## Supported files
| Format | Notes |
|---|---|
| EPUB (2 and 3) | Chapters from the book's table of contents. DRM-protected books can't be read. |
| PDF | Uses the PDF's bookmarks as chapters, otherwise "Chapter N" headings, otherwise 10-page parts. Removes running headers, footers and page numbers. Scanned pages are read with offline OCR, page by page (mixed PDFs work). Password-protected PDFs aren't supported. |
| Photos of pages (JPG, PNG, WebP, HEIC) | Offline OCR. Pick several photos at once to make one book, ordered by file name (camera photos are named by time). Works best flat, well lit and in focus. TIFF isn't supported. |
| Word .docx | Heading styles become chapters. Footnotes, comments and deleted tracked changes are skipped. |
| Word .doc (97-2003) | Chapters found from "Chapter N" style lines. Word 6/95 and password-protected files aren't supported. |
| OpenDocument .odt | Headings become chapters. Footnotes and comments skipped. |
| RTF | Any code page; headers, footers and footnotes skipped. |
| TXT | Any common encoding. Re-joins hard-wrapped lines; strips Project Gutenberg licence text. |
| Markdown .md | Headings become chapters; links, images, code blocks and formatting marks aren't read. |
| HTML | Saved web pages; h1/h2 become chapters. |
| FB2 / .fb2.zip | FictionBook, including Cyrillic encodings. |

Files can be added with the + button (several at once), with "Open with" from a file manager, or
shared to Sonable from another app (shared text works too). Each file is converted once into plain
text when imported; the original isn't kept by the app, which saves storage.
Not supported: Kindle MOBI/AZW3, DRM or password-protected files, comics.

## Text recognition (OCR)
Tesseract 5 via Tesseract4Android (Apache 2.0) with the "fast" English model (4 MB). Each page image is
first cleaned (lighting evened out, small photos enlarged), which lifted accuracy on a badly lit, blurry
test photo from 67% to 88% of words; clean scans read at about 99.5%. On a budget phone expect roughly
3-10 seconds per page. Long imports keep running with the screen off and show progress in a notification
with a Cancel button. More OCR languages are added by shipping more `tessdata/<lang>.traineddata` files
(Tamil: `tam`).

App ID `app.sonable`: it installs as a separate app from the PageVoice test builds.

## Get the APK (no Android Studio needed)
1. Create a free GitHub account and a **public** repository (public so the app can download optional voices).
2. Upload this whole folder, including the hidden `.github` folder. Easiest is git:
   ```
   git init && git add -A && git commit -m "Sonable"
   git branch -M main
   git remote add origin https://github.com/<you>/<repo>.git
   git push -u origin main
   ```
3. Open the repo's **Actions** tab. The "Build APK" workflow starts by itself (about 10 minutes).
4. When it finishes, open the run and download the **Sonable-apk** artifact (a zip).
5. Install on your phone: `app-arm64-v8a-release.apk` for almost every modern phone,
   `app-armeabi-v7a-release.apk` for older 32-bit phones. Allow "install unknown apps" when asked.

If the build fails, copy the red error lines from the Actions log and send them back.

## Android Studio instead
Run `pip install numpy sherpa-onnx==1.13.8` then `python scripts/fetch_assets.py` once, open the folder in
Android Studio (Gradle 8.9, JDK 17) and build. Set the environment variable `VOICE_BASE_URL` to where the
voice zips in `dist/voices/` are hosted if you want the in-app download to work.

## Licences (check before sharing the APK publicly)
* sherpa-onnx, Kitten TTS, PdfBox-Android and Tesseract4Android/Tesseract: Apache 2.0.
* Supertonic 3 model: OpenRAIL-M (use restrictions apply; read it before publishing the app).
* espeak-ng (used to turn text into phonemes) is GPL-3.0. Fine for personal use; publishing the app
  publicly would require complying with the GPL.

## Layout
* `formats/` one reader per file type plus format detection, `ocr/` text recognition, `epub/` EPUB 2/3 parser and library, `text/` sentence splitting, `tts/` engine and voice store,
  `player/` playback pipeline and background service, `ui/` Compose screens.
