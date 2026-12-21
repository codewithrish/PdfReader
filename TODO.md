# One App TODOs

## Deferred growth setup

- [ ] Add the active AppsFlyer Android Dev Key as `APPSFLYER_DEV_KEY` in `~/.gradle/gradle.properties`. Confirm the app is registered as `com.codewithrish.pdfreader`.
- [ ] Configure Meta and CleverTap release values using the [release setup guide](.cursor/skills/android-growth-reliability/release-setup.md).
- [ ] Confirm access to the configured Firebase project. Send a token-targeted FCM test to the owner's existing emulator only. Check foreground delivery, background delivery, notification tap and denied permission. Verify AppsFlyer OneLink attribution separately.
- [ ] Verify release event delivery in Firebase/Google Analytics, Mixpanel, Meta, CleverTap and AppsFlyer, and verify a sanitized non-fatal report in Crashlytics.
- [ ] Review the major upgrades for the credential-gated AppsFlyer, Meta, and CleverTap SDKs alongside live integration checks.

## Build verification

- [ ] Recheck Kotlin 2.5 after Hilt supports its metadata.
- [ ] Check Android 17 runtime behavior when the owner’s test emulator is running Android 17.

## Multiplatform feature parity

- [x] Add persistent imported libraries, categories, rename, search, and bookmarks on Apple, browser, and JVM desktop.
- [ ] Match Android library indexing (folder browsing/file watcher), thumbnail previews for Office/PDF cards, and full recent activity UI on every target.
- [x] Add selectable PDF text export, PDF ↔ DOCX text conversion, and text-to-PDF on Apple, browser, and JVM desktop.
- [x] Expose all 38 `PdfTool` catalog workflows across Apple, browser, and JVM desktop with local implementations for PDF edits/annotations/crop/redact/form/split/JPG/archive/compare/visual-compare/workflow, DOCX/XLSX/PPTX/ODF/CSV/EPUB/ZIP/HTML conversions, browser AES-256 PDF protect/unlock (`@cantoo/pdf-lib`), Apple Vision OCR, and Apple `Translation` (`iOS 18+` / `macOS 15+`).
- [ ] Port remaining platform-specific engines: browser/JVM on-device OCR & translation, and legacy binary `.doc`/`.xls`/`.ppt` on Apple and browsers. Re-verify Office output with the shared `abc/` sample fixtures on every target (folder not present in workspace root).
- [x] Implement isolated AES-256-GCM encrypted private gallery vaults matching the Android envelope format on Apple (Keychain + `LAContext`), browser (IndexedDB + Web Crypto), and JVM desktop (PBKDF2 + AES-256-GCM), all auto-locking on focus loss. Verified end-to-end in Playwright (browser) and JVM tamper/header tests (desktop).
- [ ] Verify the Apple private gallery's Keychain authentication and background relock on signed physical devices.
- [x] Add Gallery media filtering, custom albums, favorites, video playback, real image/PDF/video thumbnails, and Images-to-PDF across Apple, browser, and JVM desktop.
- [ ] Finish desktop and web camera scanning parity. Android and iOS now have native document-camera entry points with local image import as an alternate source.
- [x] Add persistent notes and checklists with colors, labels, archive/trash, calendar filter, sketch canvas, photos, voice memos, ZIP backup/restore, PDF/text export, and Apple/Web/Desktop reminders with smart views, custom lists, tags, flags, subtasks, recurring rules, and snooze/complete.
- [ ] Verify OS background reminder delivery across targets (iOS/macOS local notification taps/actions on device, browser/desktop alerts when closed) and verify cross-platform restore of Apple/Web photo/voice ZIP backups end-to-end.
- [x] Apply Studio design tokens, bundled Manrope/DM Sans fonts, Light/Dark/System themes, and English/Hindi localization across Apple (Liquid Glass on OS 26+), responsive browser (verified at 390px and 1440px in Playwright with 0 console/page errors), and JVM desktop.
- [ ] Complete VoiceOver/TalkBack accessibility audits across native platforms, test on-device Apple Translation language packs, and verify packaged JVM desktop builds on Windows and Linux.
- [ ] Verify physical iOS signing and distribution (`ONLY_ACTIVE_ARCH = NO` restored in Release), native macOS distribution, and the complete cross-platform regression matrix before release.

## Mobile redesign follow-through

- [ ] Finish the Library facets for recent files, favorites, Form Packs, and scans, plus selection and bulk file actions. Add an OCR text index to global search and offline voice search on iOS.
- [ ] Add a preflight size estimate and quality comparison to exact-KB compression. Verify a successful 200 KB result against representative image-heavy documents and record a 50+ page performance baseline.
- [ ] Finish advanced photo/signature editing and Form Pack integration, including adjustable crop guides, verified exam settings, one-preset workflow, linked form tools, and a deadline reminder that opens the draft.
- [ ] Validate searchable English and Hindi scans on a camera-capable iPhone and on Android. Confirm which iOS versions advertise Hindi to Vision and add a bundled fallback where needed. Finish scan review editing and selective rescan.
- [ ] Finish Hindi localization for remaining legacy screen copy and complete reusable empty-state actions across Android and iOS. Finish native reader features including PDF text selection on Android, thumbnail navigation, night mode, and reading-position persistence on iOS.
- [ ] Configure lifetime and monthly products in App Store Connect and Play Console, then implement and verify purchase, restore, and offline entitlements. Keep free form tools available throughout.
- [ ] Run the five mobile release checks with Airplane Mode, WhatsApp PDF handoff, Hindi restart persistence, a 50+ page compress, and an incorrect password. Recheck camera and private-gallery behavior on signed hardware.

## OneSend follow-through

- [x] Use shared KMP `OneSendProtocol` for Nearby, app QR, and six-digit pairing on Android and iOS. Both phones can send after accepting the connection. Verify the saved file before reporting transfer completion.
- [ ] Migrate the existing LAN transport to authenticated encryption with an established platform library. Current device-to-device sessions use local HTTP, an in-memory session, and SHA-256 file integrity verification.
- [x] Pair a physical OnePlus 11 and iPhone 16 Pro using Nearby. Send a photo from OnePlus to iPhone and verify the saved file's SHA-256.
- [x] Pair the same physical phones by scanning the OnePlus QR with the iPhone. Send one photo from the iPhone and verify the copy was published to the OnePlus Gallery.
- [ ] Complete the iPhone-to-OnePlus Nearby transfer on the same connection, the OnePlus-to-iPhone QR transfer, transfers in both directions after six-digit pairing, and the QR transfer on a LAN with no internet access.
- [ ] Verify large-file pause and resume on both phones.
- [ ] Build the `Far` encrypted internet relay backend and paired-device relay UI once server hosting is approved.

## Tools Organized v3

- [ ] Confirm a commercial Full Edit PDF SDK can initialize on a fresh offline install and handle existing text, embedded images, undo/redo, links, and Devanagari on Android. Trial shortlist is [Foxit page objects](https://developers.foxit.com/documents/development-guide/pdf-sdk-android/features/page-content/page-objects.html), [Apryse mobile](https://apryse.com/products/mobile-sdk), and [Nutrient content editing](https://www.nutrient.io/capabilities/document-editing/). Verify redistribution, bundle size, and Swift Package Manager support before choosing a vendor.
- [ ] Port the Android Tools v3 catalog, visual page manager, saved workflows, and OCR output actions to iOS after Android review.

## Kaju Assistant follow-through

- [x] Ship shared KMP `KajuPlanner` (EN/HI/Hinglish intent parser, all 38 PDF tools, compound multi-step actions, reminders, notes, settings, global search, safety confirmations), `KajuAccessPolicy.isFreeForNow = true` Pro seam, native offline-capable voice input (`SpeechRecognizer` on Android, `SFSpeechRecognizer` + `AVAudioEngine` on iOS), animated floating orb + sheet on Android and iOS, and optional open-source local LLM (`Ollama` / `llama.cpp`) JSON tool-calling connector.
- [ ] Flip `KajuAccessPolicy.isFreeForNow` to `false` and gate Kaju with verified Play Billing / StoreKit Pro entitlements when ready to monetize.
- [ ] Rebuild and sync `OneAppShared.xcframework` into `apple/Frameworks/` so iOS picks up the word-boundary reminder-title fix in `KajuAssistant.kt`.
- [ ] Add optional downloadable on-device LLM runtime (`LiteRT-LM` / `.gguf` via `llama.cpp`) for richer offline reasoning without requiring a separate Ollama/llama-server host.
- [ ] Pass `targetKb` directly into the Compress PDF workbench screen (currently Kaju pre-selects the latest PDF and shows the target KB inside Kaju's status message).
- [ ] Verify live EN/HI/Hinglish microphone speech recognition and on-device language packs on physical Android and iOS hardware.
