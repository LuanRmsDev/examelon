# LevelBadge

A pill showing a CEFR level (A1 to C2) for the overall level or one skill, with a provisional variant.

**Provide:** a `<span class="ex-level ex-level-<a1…c2>">` with the level code. While the level is provisional, use `ex-level is-provisional` (no level class) and add `<small>Provisional</small>` where there is room. Add `ex-level-lg` on result and progress headers.

- Fills come from the CEFR ramp `level-a1` … `level-c2` (sun to deep green); text is the matching `on-level-…` token.
- The provisional badge drops the ramp color on purpose: a dashed `border-strong` outline on `surface` says "not confirmed yet". Pair it with the evidence count ("2 more responses to confirm").
- Status words are exactly Not assessed, Provisional, Established, Needs update. "Not assessed" shows no badge, only the text and a "Start" action.
- Don't show a level badge with fewer exercises than the minimum evidence for that skill (see the product docs' level rules).
