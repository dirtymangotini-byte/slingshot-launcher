# Nova look and feel vs Slingshot (1.5.0)

This page records what Nova Launcher 8 and 9 look and feel like on a phone, what Slingshot
does now, and what changed in 1.5.0 to close the gap. Facts marked "unverified" are from
public sources or screenshots and were not checked on a test phone.

## Home screen

| Area | Nova 8 / 9 | Slingshot 1.4.0 | Slingshot 1.5.0 |
| --- | --- | --- | --- |
| Default grid | 5x5 on modern phones (exact Nova 9 default unverified) | 5x5 default from device profile | No change. Still device based. |
| Icon size | About 100% (sources differ: 100 or 125), labels on | Icon factor 1.0, labels on | No change. |
| Icon shape | "Default" = system mask | Follows system / Lawnchair shape options | No change. |
| Home spacing | Tighter edges, dock sits close to the bottom edge | Horizontal and vertical padding factor 1.0, dock bottom factor 1.0 | Dock bottom factor default goes from 1.0 to 0.8. This puts the dock a little closer to the bottom edge. |
| Dock | Clear background, 5 icons, labels off, dots page indicator above dock | Clear by default, 5 icons, labels off, dots or line indicator | No change. Dots stay the default. |
| Home search bar | Off by default in Nova. Settings offer a search bar at the top of the home screen | Top search bar (Smartspace/QSB layout) was always placed; dock search bar optional | New "Home search bar" setting: Off (default), Top, or Above the dock. Off also frees the first row. |
| Search bar look | Rounded pill, Material You surface | Dock search bar style settings (provider, themed, radius) | Style still comes from the dock search bar entries. The new setting only chooses the position. |
| Page transition | "Simple" default | Slingshot "Simple" effect default | No change. |

## Folders

| Area | Nova 8 / 9 | Slingshot 1.4.0 | Slingshot 1.5.0 |
| --- | --- | --- | --- |
| Default folder look | Window: rounded card, about 33% transparent, Material You surface, folder name under the card | Rounded card, 100% opaque by default, per-folder colour and sort | Default background opacity 1.0 to 0.67 (about 33% transparent), matching Nova's Window look. |
| Immersive folder | Full screen sheet, opaque, no folder card, name hidden | Missing | Built: Folder settings -> Folder style -> Window / Immersive (full screen). Immersive fills the screen, has no rounded card and hides the folder name. |
| Folder open / close animation | Circle or Zoom reveal from the folder icon | Folder bounds clip animation from the icon | Same clip animation now runs from the icon to the full screen for Immersive. |
| Folder name | Hidden in Immersive | Name shown under the card | Name hidden in Immersive. |

## App drawer

| Area | Nova 8 / 9 | Slingshot 1.4.0 | Slingshot 1.5.0 |
| --- | --- | --- | --- |
| Layout | Vertical alphabetical grid, opaque card background | Vertical grid, rows setting 3 to 8 | No change. |
| Fast scrollbar | Off by default | On by default | Off by default (still in App drawer settings). |
| Drawer search bar | Optional | On the drawer page | No change. |
| Tabs | Off by default | Off by default | No change. |

## Long-press menu and shortcuts

| Area | Nova 8 / 9 | Slingshot 1.4.0 | Slingshot 1.5.0 |
| --- | --- | --- | --- |
| Popup style | Material You recoloured popup, tight rows | Material You popup option on by default | Same. |
| Row height | Compact (Nova exact dp unverified) | Option row 52 dp, shortcut header 52 dp | Option row and shortcut header go from 52 dp to 48 dp. |
| Shortcut sheet | Rounded sheet with app icon header and shortcuts | Deep shortcut sheet from the popup | No change. |

## Recovery / launcher menu, settings and splash

| Area | Nova 8 / 9 | Slingshot 1.4.0 | Slingshot 1.5.0 |
| --- | --- | --- | --- |
| Splash | App icon on the launcher background colour | Theme default splash | Splash set to the deep navy Slingshot colour with the Slingshot icon. |
| Settings structure | One list with sections: Home screen, App drawer, Folders, Search, Cards, Look & feel, Gestures & inputs | One clean list with the same groups (Slingshot: Home screen, Dock, App drawer, Folders, Look & feel, Gestures, Backup) | Same list, no new page. New rows sit in Home screen (Home search bar) and Folders (Folder style). |
| Section headers | Small, tinted, compact | 48 dp heading, 32 dp inset, primary colour, semi bold | 36 dp heading, 20 dp inset, same colour and weight. |
| Row density | About 48 dp rows, 16 sp title | 56 dp Material rows, titleMedium title, bodyMedium description, 16 dp side inset | Title bodyLarge, description bodySmall, 12 dp group inset, tighter heading and description padding. |
| Accent colour | Material You dynamic colour | Material You dynamic colour | No change. |
| Accounts, AI, ads, themes store | Nova 9 adds AI, themes and ads | Not present | Still not present. Slingshot stays free, local and offline. |

## Still different from Nova, and why

- **Landscape lock**: not built. It needs a new manifest/activity orientation path and was
  not part of the visual pass.
- **Drawer background transparency**: still not built. The Nova backup format for drawer
  transparency is not verified, so importing it could set a wrong value. Drawer background
  stays a solid card.
- **Search bar style**: position is now a Slingshot setting. The exact Nova pill colours
  still depend on the search provider and the themed search bar option.
- **Nova 9 AI, themes store and ads**: deliberately left out. Slingshot stays free, local
  and offline.
- **Exact dp values**: Nova's private layout values were not measured on a phone. The values
  above are close matches, not copies.
