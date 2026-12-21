# Making a mod

A mod is one `.json` file that changes how the app looks and what's in it. You
don't need to know how to code. Two examples to copy are in [`mods/`](../mods).

**To use one:** put the file on your phone, then open **••• → Mods → Add a mod**.
**To share your own workouts and foods:** use **Share my workouts & foods as a
mod** on the same page; the app writes the file for you.

Mods are data, never code. They can't read your history or go online, so a mod
from a stranger is safe to try. To change something a mod can't, edit the app's
source.

## The file

```json
{
  "format": 1,
  "id": "my-first-mod",
  "name": "My first mod",
  "author": "Your nickname",
  "version": "1.0",
  "description": "What it does.",
  "theme": { "accent": "#FF7A59" }
}
```

`format`, `id` and `name` are required, plus at least one of the four sections
below. `id` is lower-case letters, numbers and dashes. Adding a mod with an `id`
you already have replaces the old one, so keep it the same when you update.

| Section | What it does |
|---|---|
| `theme` | `accent`, plus `dark` and `light`, each with any of `background`, `card`, `panel`, `field`, `text`, `mutedText`, `border`. Colours are `#RRGGBB`. Needs Android 11 or newer. |
| `labels` | Renames tabs. Keys: `today`, `progress`, `food`, `body`, `cardio`, `prs`, `awards`, `check`, `mods`. Up to 24 characters. |
| `workouts` | Each has a `name` and `exercises` with `name`, `weightKg` (0 = bodyweight), `sets`, `reps`, `restSeconds`. They appear with a ◆ in Today's template list. |
| `foods` | Each has `name`, `cals`, `protein`, `carbs`, `fats`. They appear as quick-add buttons on the Food page. |

## Limits

- 256 KB per file, 50 workouts, 30 exercises per workout, 200 foods.
- Colours that would make text unreadable are refused.
- If two mods change the same thing, the one switched on last wins.
