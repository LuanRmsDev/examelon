# Examelon design handoff

This folder is the design source for the Examelon app (English exam prep, Android, iOS and web). It is a snapshot exported on Nov 22, 2026 from the claude.ai artifacts linked at the bottom. Build the UI from it; don't redesign.

## What is where

| Path | What it is | Use it for |
| --- | --- | --- |
| `design-spec.md` | Screen-by-screen spec: navigation, every screen's content and copy, components, themes, open items | What each screen contains and says |
| `../docs/` (start at `../docs/README.md`) | Product requirements (functional, UX, scoring, architecture, roadmap) | Behavior, data and business rules |
| `tokens.json` | All design tokens: colors (light and dark), type scale, spacing, radius, shadows, sizes | The single source of truth for values |
| `tokens.css` | The same tokens as CSS variables, with a `[data-theme="dark"]` block | Web implementation |
| `README.md` | Brand rules: voice and copy, color usage, type, spacing, logo, icons | How to apply the tokens |
| `components` | Reference components (`bundle.css`, a preview and README per component) | Component behavior and states |
| `assets` | Logo SVGs and the 8 custom icons (24 px, 2 px stroke) | Use these files; never redraw the logo |
| `screens/mobile`, `screens/web` | Every screen as static HTML plus a PNG, in light and dark | Exact layout, spacing and styling |
| `screens/components` | The 9 component sheets as HTML plus PNG | Variants and states |
| `screens/source` | The original canvas files (`.dc.html`, with template syntax) | Only if the static HTML is unclear |
| `app-icons` | Android adaptive icons and iOS asset catalogs; see its README | Drop-in launcher and store icons |

## Rules

1. Take every color, size, radius and font from `tokens.json` by token name. Never hard-code a hex value that a token covers. On Android and iOS, create a theme that maps each token name one-to-one (for example `canvas`, `surface`, `ink`, `brand`, `on-brand`).
2. Support light, dark and "System" themes. The Profile screen's Appearance setting chooses between them; System follows the device.
3. App copy is English only, sentence case, and must match `design-spec.md` word for word unless a product doc says otherwise.
4. Fonts: Bricolage Grotesque (titles, badges, numbers) and Instrument Sans (everything else), both from Google Fonts. Bundle them in the mobile apps.
5. Navigation: a bottom bar on mobile, a left sidebar on web, both with Home, Exams, Practice and Profile (the design files still say "Tests").
6. When the product docs and the design spec disagree on UI (for example, the tab names in `../docs/04-user-experience.md`), follow the design spec; it is newer.
7. Names, levels and dates in the screens are sample data (Maya Santos, B2). Don't ship them.
8. The PNG screenshots were rendered without the brand fonts (Inter stands in), so take type from the tokens and the HTML, not from the PNGs.
9. Items in `design-spec.md` under "Open items" are not designed yet. Ask before inventing those screens.

## Previewing

Open any file in `screens` in a browser (online, so the fonts load). Links between screens work, and `Examelon-Design-System.html` is a one-page visual guide to the whole system.

## Live sources

These are newer than this folder if they have changed since the export date:

- Design system: https://claude.ai/artifact/GCVv9UmLStoCcDDpA2jb8B
- Screens (canvas, Mobile and Web pages): https://claude.ai/artifact/PeNb5UZRwqAMFGvnajj1Ah
- Design spec doc: https://claude.ai/artifact/T3fCGLB3buXC4CUod34SyC
