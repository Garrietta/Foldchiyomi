# Changelog

All notable changes to Foldchiyomi are documented here. For the changes it inherits from Mihon, see [Mihon's changelog](https://github.com/mihonapp/mihon/blob/main/CHANGELOG.md).

## [v1.8.2] - Unreleased

### Added
- **The reading pile.** What you're reading stands next to the bar on every page, with the last one in front. Tap it and you're back on the page where you stopped. Slide across the pile, or tap the ones behind, to choose another; let go to read it, or move your finger up to leave them all. **⋮ → Take off the pile** puts one away until you read it again. Settings → Appearance → **Recent comics next to the bar** turns the pile off; the bar then takes the room and names the place you're in.
- **Slide along the bar.** The marker follows your finger, with the name above it, and you go to the place where you let go. A flick goes to the next one.
- **Updates come straight from GitHub.** When there's a new build the app says so once, and after that it waits at the top of **More**, with a mark on the bar. One tap downloads it, checks it and hands it to Android to install.
- **New issues hang on a rack of their own,** a shelf for each day, with several issues of a comic together. On the open phone the one you tap is held up on the left. Upcoming issues are behind the calendar.
- **Something to go on with after the last issue.** Past the last page of the newest issue the reader says when the next one is likely, and shows the rest of your pile.
- **Your library is a bookcase.** What you're reading faces out, everything else shows its spine in the colour of its cover, and a longer series makes a thicker book. Tap a comic to take it off the shelf: on the open phone it's in your hand on the left page, with Read, All issues and the rest under it; on the cover screen it's held up in front of the shelf. The old grids and the list are still under Filter, sort and view.
- **Categories are boxes in the bookcase,** the way a collector keeps them: a white box each, with the name on a label and the cover of its longest series next to it. Tap one and the lid comes off, the comics come up and its own shelves open. Back, or a tap on Library in the bar, puts them away again. Searching looks in every box at once. The grids and the list still have tabs.
- **Every source is a shop.** They stand along a street with their newest comics in the window, one for what's on the phone and an empty one at the end for the next source. Inside, comics hang on a wire wall, new arrivals first. Take one down to see how many issues it has and add it to your library.
- **Sort with Gemini.** With a Gemini API key of your own (Settings → Library), Gemini says who and what every comic is about, and the whole library sorts itself into boxes: families like the X-Men, characters with enough comics for a box of their own, and the rest by publisher. It waits by itself when Gemini is too busy, and finds a place for every comic you add later. Comics you move by hand stay where you put them, and a sort can be undone. A free key is enough: when the day's allowance for one model is gone it carries on with a smaller one.
- **What you read stays in your library.** Start reading a comic in a store and it's added right away, so you can find it again, and Gemini puts it in the right box. Comics you read in the last month are added once as well. Settings → Library → **Add comics when you read them** turns it off, and incognito mode never adds anything.
- **A shop that checks who's there no longer fails your whole library.** When a site wants to see a browser first, the update stops there after two comics instead of asking for every one, and goes on with the other shops. Open the site's page once, from the notification or the message in the library, and go through its check: the app notices, closes the page and updates the comics that were waiting. The same goes for a single comic.

### Changed
- **One floating bar for getting around,** on both screens: Library, Stores, New issues and More. History is under More, or next to it on the open phone, and extensions and migration are under Stores → ⋮ → Manage sources.
- **A series opens like a comic:** the cover turns back, and inside are the title page with everything you can do with it, and the issues. The pages meet at the fold.
- **The reader's buttons are split into two groups**, one for each thumb, with labels and a switch for bubble zoom.
- **Neutral colours with one blue.** The default theme no longer follows the wallpaper; pick Dynamic in Settings → Appearance for that.
- **Made for comics:** left to right is the default, the reader no longer asks for a direction, and chapters are called issues. The settings for both are still there.
- **New icon:** the reading pile, with one comic being pulled out. The others that were drawn are in `art/logos`.
- **The tap zones** shown the first time you open the reader are grey and blue instead of red, orange and green.

### Fixed
- **Folding or opening the phone started the app's screen over.** The library, stores and series pages now rearrange themselves in place and keep where you were.
- **The page you stopped on could be saved wrong** after turning pages quickly, because an earlier page could be written last.
- **A crash when leaving a comic archive** while one of its pages was still being decoded.
- **Comic archives were read from the start again for every page,** which made later pages of a .cbr slow to appear. The next page now carries on where the last one ended.
- **"Volume 10" came before "Volume 2"** when sorting by title.
- **Opening another comic while one was open did nothing,** for example from a notification about a new issue.
- **One character's comics could end up in two boxes,** like The Incredible Hulk under More Marvel next to a box for the Hulk, when Gemini gave him another family from one comic to the next. The answers are now made to agree with each other and with the titles, and libraries that are sorted already are tidied up by themselves.
- **Sites were asked for the same check many times at once,** once for every picture on a page. Now one check is enough for all of them, and a site that has just said no is left alone for two minutes. A long update also takes a breath between comics from the same shop.
- **A check that went through could still count as failed,** because the app waited for the site's whole page to load, ads included, before it looked. It now looks four times a second and goes on as soon as the site lets it in.
- **A comic that a site refused once ended up in the list of errors,** even if the next one went through. It gets a second try at the end of the update now, and waits for you to open its page if that doesn't help either.
- **Pages were fetched one at a time** when reading online; now two, and the page cache makes room for more than one large issue.
- **Downloads** no longer retry pages the source says don't exist, and list the folder once instead of once per page.
- **The cover on the cover screen crashed the reader** when the phone took the outer screen back and offered it again, as around the notification shade or an app switch: the new window sometimes came before its display. It is now tried again a moment later instead.

## [v1.8.1] - 2026-10-27

### Fixed
- **The reader crashed on opening in 1.8.0**, on every device. The WebGPU library the build pulls in had been republished upstream with a native library that no longer matched its classes; the build now carries its own, checked copy.

## [v1.8.0] - 2026-10-27

### Added
- **The cover on the cover screen.** While the phone lies open, its outer screen shows the cover of what you're reading, like a book's cover facing out. Off by default: **Settings → Reader → Cover on the cover screen**. It uses Android 14's dual-screen mode, so it needs a foldable that offers its outer screen to apps; the phone takes the screen back when it folds or saves power.
- **Page turn sound.** A soft paper flip as a page turns over, off by default: **Settings → Reader → Paged → Page turn sound**, or the reader's settings sheet. It plays as a system sound, so silent mode mutes it.

## [v1.7.1] - 2026-10-16

### Fixed
- **Swiping through bubbles picked up faces, gloves and other white bits of the art.** A bubble found for the sequence now has to hold lettering: a few marks of about one height, side by side. Tapping a bubble is unchanged.
- **Swiping from a tapped bubble jumped elsewhere** when the sequence hadn't found that bubble itself. It is now placed in the order like the rest.
- **Swipe down for the next bubble**, up for the previous: reading runs down the page.

## [v1.7.0] - 2026-10-15

### Added
- **Swipe from bubble to bubble.** With a bubble open, swipe up for the next one and down for the previous, in reading order: right to left for manga, left to right for comics, panel by panel. Past the last one, it closes. The order is read off the page's panels, so an unusual layout can trip it; a tap on any bubble puts it right.
- **Bottom edge menu**, a new tap zone layout: only the bottom edge of the screen opens the menu, and a tap anywhere else does nothing. For reading with bubble zoom and no tap-to-turn, where a missed bubble used to bring the menu up.

## [v1.6.0] - 2026-10-15

### Added
- **Zoom to panel.** Settings → Reader → Paged → Zoom to panel, or the switch in the reader's sheet. The bubble gesture on artwork then zooms the page to frame the panel under it; another one zooms back out. It finds panels by the white gutters between them, so it skips borderless panels and dark pages, where it zooms in as usual.

### Improved
- **Tap another bubble while one is open** and it opens in its place. A tap on the open bubble, or anywhere else, closes it as before.
- **The icon's colours are inverted:** a light book on navy, rather than navy on paper.

### Fixed
- **Bubble zoom by long press opened the page menu instead.** A held finger jitters a pixel or two, which started a page turn a hair wide; that stopped the bubble opening. The press now takes the gesture and undoes the jitter.
- Zooming to a panel is paced like the double tap zoom, so the way in and the way out match at every animation speed setting.
- The bubble zoom gesture can be picked in the reader's own settings sheet too.

## [v1.5.0] - 2026-10-08

### Added
- **A new icon**, designed by a reader from the community: an open book of panels, with a speech bubble saying 折.
- **Shift spread pages.** A button in the reader's bottom bar, shown in two-page view, pairs the chapter's pages the other way round, for a chapter whose first page is half of a spread rather than a lone cover.
- **Fit height and original size apply to two-page spreads.** Pick them under scale type, and a spread grows past the screen's width, to pan.
- **Bubble zoom by long press.** Settings → Reader → Paged → Bubble zoom gesture. A long press that finds no bubble opens the page menu as before.

### Improved
- Bubble zoom opens faster, and follows the double tap animation speed setting: Fast and No animation apply to it too.
- In two-page view, a bubble cut by the seam between the pages now opens; before, touching the page's inner edge disqualified it.

## [v1.4.0] - 2026-10-02

### Added
- An empty library now shows how to read comics already on your phone, in three steps with a picture of the folder layout, and buttons to open Local source and the storage folder setting.

### Changed
- Reading modes have names that say what they're for: **Right to left (Manga)**, **Left to right (Comics)** and **Long strip (Webtoon)**.

## [v1.3.2] - 2026-10-01

### Fixed
- Reader settings that did nothing now work, or are hidden where they can't. Some were left over from Mihon's older readers and never reached Foldchiyomi's.
  - **Double tap to zoom** can be turned off in the paged reader too, and the webtoon switch now works. Bubble zoom still opens bubbles with it off.
  - **Double tap animation speed** applies.
  - **Animate page transitions** off turns page turns into a cut.
  - In the webtoon modes, tap zones, inverted tapping and crop borders follow the **Webtoon** section's settings, as the settings screen says they do.
  - Hidden while the high-quality renderer is on, since it has no use for them: splitting and rotating wide pages, webtoon side padding (the reader's own page width slider replaces it) and the menu-hide sensitivity. Scale type lists only the types it supports, and notes that a two-page spread always fits the screen.
  - **Dual page view** is in Settings → Reader → Paged as well as in the reader's sheet.

## [v1.3.1] - 2026-10-01

### Improved
- Bubble zoom works on Western comics. Their lettering is denser and runs into the bubble's outline, bubbles get joined together, and some have spiky outlines; most of those were skipped. On a page of *Batman: Year One*, 25 of 26 bubbles and narration boxes now open, up from 11, while lettering laid straight over artwork still doesn't.

### Fixed
- Turning a single page with a black reader background showed the back of the sheet almost black. It's paper-white again, with the print showing faintly through.

## [v1.3.0] - 2026-10-01

### Added
- Dual page view has a new **When unfolded** mode, now the default: two pages on a foldable's inner screen, one page on its cover screen, switching by itself as you fold and unfold. Pick it under the reader's settings, **Dual page view**.
- The first time you open a series, the reader asks how it reads: right to left for manga, left to right for comics, vertical or webtoon. The answer is saved for that series. Turn it off with **Don't ask again**, or under **Settings → Reader → Ask for each new series**.

## [v1.2.0] - 2026-10-01

### Improved
- Bubble zoom is sharper and cleaner. The bubble is enlarged with ArtCNN, a small neural network made for upscaling line art that runs on the phone's GPU, so lettering gets real edges instead of blur. The paper is cleaned to white and the ink to black, which clears up the grey haze and JPEG noise of low-quality scans. Colour is left alone.
- Bubble zoom can be turned off: **Settings → Reader → Paged → Bubble zoom**, or in the reader's own settings sheet.

## [v1.1.0] - 2026-10-01

### Added
- Bubble zoom: double-tap a speech bubble and it lifts off the page, enlarged and sharp, the way Google Play Books does it. Tap anywhere to put it back. Where the tap isn't on a bubble, double-tap zooms in as before.

## [v1.0.0] - 2026-09-30

First release. Based on Mihon 0.20.4 with its unreleased changes as of late September 2026.

### Added
- Interactive page curl, the default page transition. Grab a page by its edge or corner and it rolls over after your finger, showing the back of the sheet and casting shadows. It works in single-page and two-page spreads, backward, and right-to-left.
- Foldchiyomi identity: name, `app.foldchiyomi` package, the 折 icon and a monochrome themed icon.
- Signed releases on GitHub, with in-app update checks against this repository.

### Changed
- Two-page spreads are on by default.

### Removed
- Firebase analytics and crash reporting: never included in any build.

[v1.2.0]: https://github.com/GarrettKK/Foldchiyomi/releases/tag/v1.2.0
[v1.1.0]: https://github.com/GarrettKK/Foldchiyomi/releases/tag/v1.1.0
[v1.0.0]: https://github.com/GarrettKK/Foldchiyomi/releases/tag/v1.0.0
