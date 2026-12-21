# Making a mod

There are two kinds:

- **Restyle mods** are one `.json` file: colours, fonts, shapes, the bar, and what
  each page shows. You don't need to know how to code.
- **Screen mods** are one `.html` file that draws a whole new Today page.
  See [Making your own Today screen](#making-your-own-today-screen).

There are examples to copy in [`mods/`](../mods).

**To use one:** put the file on your phone, then open **••• → Mods → Add a mod**.

**To get out of one:** switch it off on the Mods page, or hold the app's icon on
your home screen and tap **Turn off all mods**.

Mods can't go online or send your data anywhere. Restyle mods contain no code at
all. Your exercises, foods and history are never part of a mod.

## The file

```json
{
  "format": 1,
  "id": "my-first-mod",
  "name": "My first mod",
  "author": "Your nickname",
  "version": "1.0",
  "description": "What it does.",
  "theme": { "accent": "#FF7A59" },
  "style": { "corners": "round", "font": "serif" },
  "tabs": ["today", "food", "progress"],
  "labels": { "today": "Train" },
  "icons": { "food": "🍎" },
  "pages": { "today": ["week", "exercises"] }
}
```

`format`, `id` and `name` are required, plus at least one of the parts below.
`id` is lower-case letters, numbers and dashes. Adding a mod with an `id` you
already have replaces the old one, so keep it the same when you update.

### `theme`: colours

`accent`, plus `dark` and `light`, each with any of `background`, `card`,
`panel`, `field`, `text`, `mutedText` and `border`. Colours are `#RRGGBB`. Needs
Android 11 or newer; everything else works on any phone. Colours that would make
text unreadable are refused.

### `style`: shape and feel

| Option | Choices (the normal look first) |
|---|---|
| `font` | `default`, `condensed`, `serif`, `mono`, `casual` |
| `corners` | `soft`, `square`, `round` |
| `spacing` | `normal`, `compact`, `roomy` |
| `cards` | `filled`, `outlined` |
| `headline` (the big card on Today) | `gradient`, `solid`, `plain` |
| `bar` | `floating`, `full` |
| `barPosition` | `bottom`, `top` |
| `barNames` | `show`, `hide` |

### `tabs`, `labels` and `icons`: the bottom bar

`tabs` lists what's on the bar, in order. `labels` renames tabs (up to 24
characters) and `icons` gives them an emoji or symbol. All three use these names:
`today`, `progress`, `food`, `body`, `cardio`, `prs`, `awards`, `check`, `mods`.

The ••• button is always there, so nothing gets lost. Turning the mod off brings
your own bar back.

### `pages`: what each page shows

List a page's sections in the order you want. Sections you leave out are hidden,
except the ones marked *, which move to the end instead because the app needs them.

| Page | Sections |
|---|---|
| `today` | `headline`, `week`, `exercises`* |
| `progress` | `lift`, `calendar` |
| `food` | `rings`, `calories`, `quickadd`*, `log`*, `targets` |
| `body` | `chart`, `goal`, `entries`* |
| `cardio` | `stats`, `entries`* |

## Using several mods

Mods combine. If two change the same thing, the one switched on last wins.

## Making your own Today screen

A screen mod is a web page: HTML, CSS and JavaScript in one `.html` file. The
settings go in a block inside it, the same ones as above. `theme`, `style` and the
rest work here too, so one file can restyle the app and replace Today.

```html
<script type="application/json" id="mod">
{ "format": 1, "id": "my-screen", "name": "My screen" }
</script>

<h1 id="title"></h1>
<div id="list"></div>

<script>
  app.onChange(day => {
    document.getElementById("title").textContent = day.title;
    document.getElementById("list").replaceChildren(...day.exercises.map(e => {
      const b = document.createElement("button");
      b.textContent = (e.done ? "✓ " : "") + e.name;
      b.onclick = () => app.tick(e.id, !e.done);
      return b;
    }));
  });
</script>
```

**To try it on a computer:** download this project, open
[`docs/preview.html`](preview.html) in a browser and pick your file.
[`one-at-a-time.html`](../mods/one-at-a-time.html) and
[`control-room.html`](../mods/control-room.html) are complete examples.

### What you can call

| | |
|---|---|
| `app.onChange(f)` | Runs `f(day)` now and after every change. Draw the page here. |
| `app.tick(id)`, `app.tick(id, false)` | Tick or untick an exercise. Only works for today. |
| `app.open(id)` | Open the exercise, to log sets and use the rest timer. |
| `app.edit(id)` | Open the app's edit window. |
| `app.add()` | Open the app's window for adding an exercise. |
| `app.menu()` | Open the ⋮ menu: templates and rest days. |
| `app.day("2026-01-31")` | Show another day. `onChange` runs with it. |
| `app.page("food")` | Go to another page; the names are the same as for `tabs`. |

**One tap, one action.** Everything except `onChange` only works right after the
user touches the screen, and once per touch. A mod can't do things by itself.

### What `day` contains

```js
{
  date: "2026-01-31", today: "2026-01-31",  // the day shown, and the real today
  title: "Push day", rest: false, streak: 4,
  unit: "kg",                               // or "lbs"; weights are already converted
  exercises: [{ id, name, group: "Push", weight: 60, sets: 4, reps: 6,
                restSeconds: 90, setsDone: 2, done: false }],  // weight 0 = bodyweight
  week: [{ date, status }],                 // Monday first: "done", "missed", "planned" or "free"
  food: { calories: { eaten, goal }, protein: …, carbs: …, fat: … }  // goal 0 = not set
}
```

`group` is Push, Pull, Legs, Arms, Core or Other. Put names on the page with
`textContent`, not `innerHTML`.

### Matching the app

Use these CSS variables and your page follows the user's colours, light or dark:
`--background`, `--card`, `--panel`, `--text`, `--muted`, `--border`, `--accent`,
`--on-accent` (text on the accent), `--radius` and `--font`.

### Limits

- Nothing loads from outside the file, and links don't open. Put pictures and fonts
  in the file as `data:` addresses. The whole file can be 256 KB.
- There's no storage: `localStorage` doesn't work and the page starts fresh each time.
- `alert()` and `prompt()` do nothing.
- If the page has an error, the app shows it with a button to turn the mod off. If it
  crashes or freezes, the normal Today comes back.
