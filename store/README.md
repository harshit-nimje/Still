# Play listing graphics

Uploaded by hand to Play Console → Grow → Store presence → Main store listing.

| File | Size | What Play asks for |
| --- | --- | --- |
| `icon-512.png` | 512 × 512 | App icon, 32-bit PNG, no transparency. Rendered from `res/drawable/ic_fg.xml` + `res/values/colors.xml` — the same dot on the same near-black. |
| `feature-graphic-1024x500.png` | 1024 × 500 | Feature graphic, opaque JPEG or PNG, no text or logo near the edges. |

Screenshots for the listing are in [`../docs/screenshots/`](../docs/screenshots/) — Play wants at least 2
phone shots, 16:9 or 9:16, between 320 and 3840 px on a side.

The launcher icon itself stays a vector adaptive icon (`res/mipmap-anydpi-v26/ic_launcher.xml`). The PNG
mipmaps next to it are fallbacks for tools that still ask for a bitmap; they are rendered from the same two
colours.

To regenerate both store images after a design change, edit and re-run the renderer that produced them, or take
`ic_launcher.png` at 512 and rebuild the feature graphic from the same palette:

- background `#07080A` (`res/values/colors.xml` → `icon_bg`)
- dot `#8E9CFF`, radius 14/108 of the icon's width (`res/drawable/ic_fg.xml`)
- wordmark: Fraunces, `res/font/fraunces.ttf`
