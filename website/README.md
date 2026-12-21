# The mod website

Pages for browsing and downloading the mods in [`../mods`](../mods). It isn't online yet.
The site's name and links are in `site.json`.

**To see it:** install [Node](https://nodejs.org) 22 or newer, then in this folder run
`node build.mjs` and open `dist/index.html` in a browser.

**After adding or changing a mod:** run `npm install` once and
`npx playwright install chromium` once, then `npm run pictures`, and commit the new
pictures. The build stops if a mod has no picture, but can't tell if one is out of date.

| File | What it does |
|---|---|
| `mods.mjs` | Reads the mods and prepares the downloads |
| `phone.mjs` | Draws the app's Today page with a mod on, for the pictures |
| `pictures.mjs` | Takes the pictures |
| `build.mjs` | Writes the pages into `dist/` |

- Downloads are always `.json`, the same as the app's own **Share mod**. A screen mod's
  `.html` would run its code on the website's address if someone opened it there.
- `phone.mjs` copies sizes and colours from the app's layouts. If Today changes in the
  app, change it there too.
- The site loads nothing from other websites. The Archivo font is in `fonts/` with its licence.
