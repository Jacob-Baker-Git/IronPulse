# Making a mod

A mod is one `.json` file that changes how the app looks and is laid out. You
don't need to know how to code. There are examples to copy in [`mods/`](../mods).

**To use one:** put the file on your phone, then open **••• → Mods → Add a mod**.

Mods are data, never code. They can't read your workouts or go online, so a mod
from a stranger is safe to try. Your exercises, foods and history are never part
of a mod.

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
