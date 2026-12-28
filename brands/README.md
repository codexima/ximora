# Brands

One folder is one copy of the app. The folder's name is lowercase letters and digits, and becomes the name of the Android build.

```
brands/rumah/
  files/brand.json      required
  files/...             the images that brand.json names
  android/drawable/     optional: the launcher icon
```

The web client and the Android app read the same `files/`.

## brand.json

| Setting | What it does |
|---|---|
| `name` | Shown in the browser tab, in the menu and inside the app. On Android also under the icon. |
| `android.applicationId` | The Android package id. It has to be unique on a phone. Changing it later makes Android see a new app. |
| `language` | The language it starts in: `id` (Indonesian), `en` (English) or `device`, which follows the phone or browser. Without it: `device`. Everyone can change it inside the app. |
| `agents` | Ids of Nouride agents to show as projects, besides the main agent and the projects made in the app: `["librarian"]`. Without it: none. See [Which agents show](../README.md#which-agents-show). |
| `icon` | The browser tab icon, SVG or PNG. |
| `logo`, `logoDark` | The logo as an image. PNG or WebP works in both clients, SVG only on the web. `logoDark` is optional. |
| `mascot` | Images for five moments: `hello`, `working`, `asking`, `offline`, `empty`. Leave out any you don't have. |
| `colors` | Only the ones you change, each as `[light, dark]`. The names are in `shared/colors.json`. |
| `tileColors` | The four color sets of the project tiles: ground, shape, dots. |
| `cover` | The tile on the new chat screen: `{ "colors": 0-3, "pattern": 0-3 }`. |
| `art` | A file with vector drawings, made by `shared/draw.mjs`. Only needed for a brand that is drawn in code. |

Without a logo the first letter of the name is used. Without a mascot, the logo greets and three dots show that an agent is working.

```json
{
  "name": "Rumah",
  "icon": "icon.png",
  "logo": "logo.png",
  "mascot": { "hello": "hello.png", "empty": "sleeping.png" },
  "colors": { "accent": ["#1f6b3a", "#8fe0a8"], "onAccent": ["#ffffff", "#06240f"] },
  "android": { "applicationId": "com.example.rumah" }
}
```

## Launcher icon

Put these in `android/drawable/`, as a vector drawable (`.xml`) or an image of 432 x 432 pixels (`.png`, `.webp`):

- `app_icon_foreground`: the drawing, inside the middle two thirds
- `app_icon_background`: what is behind it
- `app_icon_one_color`: the same drawing in one color, for themed icons

Without the `android/` folder your build gets the default icon. If you change the `backdrop` color, also set it in `android/values/brand.xml` and `android/values-night/brand.xml`, so the first moment after launch has the right color.

Check a brand with `node shared/check.mjs`: it looks for missing files, and for text that would be hard to read in your colors.
