# BUBU motion: "stage"

Motion for the purple stage style (deep purple scenes, white working sheets, lilac light, lime for the chosen thing).
One rule above all: motion shows what changed and where to look next. It never delays a tap.
Every animation below has a reduced-motion version: if the system asks for less motion (Android "Remove animations"
/ animator scale 0, iOS Reduce Motion), entrances become a 150 ms crossfade and every loop stops.

## Tokens

| Token | Value | Use |
| --- | --- | --- |
| ease.stage | cubic-bezier(0.2, 0.8, 0.2, 1) | entrances, route drawing |
| ease.exit | cubic-bezier(0.4, 0, 1, 1) | things leaving |
| spring.pop | damping 0.72, stiffness 380 (iOS: response 0.38, dampingFraction 0.72) | selection, badges, pins |
| spring.sheet | damping 0.82, stiffness 300 (iOS: response 0.5, dampingFraction 0.82) | bottom sheets, nav indicator |
| dur.press | 120 ms | press scale 0.97 |
| dur.short | 220 ms | toggles, chips, focus ring |
| dur.medium | 360 ms | cards rising |
| dur.long | 600 ms | numbers counting, screen entrance total |
| stagger | 60 ms per block, at most 6 blocks | entrances |

## Signature moments

1. **Curtain up (splash, max 1.6 s, skippable by any tap).** Deep purple stage. Lilac light blooms from the lower right (alpha 0 to 1, 700 ms, ease.stage).
   At 200 ms the B mark scales 0.86 to 1 and fades in (spring.pop). At 520 ms the wordmark "bubu" rises 12 dp and fades in.
   At 900 ms a lime underline draws under the wordmark (0 to 100 % width, 300 ms). Then crossfade into the app.
2. **Screen entrance.** Blocks rise 16 dp and fade in, 360 ms, ease.stage, 60 ms apart, top to bottom.
3. **Composer focus.** The lilac ring fades in and grows from 0 to 2 dp offset, the soft glow shadow widens (220 ms).
4. **Selection pop** (Voiture or Moto, a request, a rating chip). Background crossfades to lime (220 ms), the card springs from 0.97 to 1 (spring.pop), the tick badge scales in from 0.
5. **Press.** Every tappable card and button scales to 0.97 while pressed (120 ms) and springs back.
6. **Route draw.** The route line draws from start to end (900 ms, ease.stage), then the destination pin drops 10 dp with spring.pop.
7. **Map life.** "You are here" pulses a ring 0 to 22 dp, alpha 0.35 to 0, every 2.4 s. Nearby car markers glide to new positions (300 ms) and turn smoothly.
8. **Driver arriving.** The car marker moves along the dashed route as positions arrive; the minutes number slides up when it changes.
9. **Requests list (driver).** A new request slides in from the top with spring.pop and its border flashes lime for 400 ms. The expiry bar shrinks linearly. An expired or taken request collapses (height and fade, 260 ms).
10. **Numbers.** Prices at arrival, earnings totals and stats count up over 600 ms (tabular digits so nothing jumps).
11. **Stars.** On tap, stars fill one after another, 50 ms apart, each with a small spring.
12. **Online switch (driver).** The knob springs across (spring.pop); while online, a lime ring pulses around it every 2.4 s.
13. **Bottom sheet and nav.** Sheets slide up with spring.sheet. In the floating nav the dark active circle slides to the tapped item (spring.sheet) instead of jumping.
14. **Stage ambience.** On deep purple screens the lilac light drifts 12 dp back and forth over 6 s. Off with reduced motion and in battery saver.
