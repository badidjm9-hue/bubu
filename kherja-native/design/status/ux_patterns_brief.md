# UX patterns brief: best-in-class ride and delivery apps, applied to BUBU

Visual identity stays **Aqua Splash** (tokens, logo, `design-reference/`). This brief borrows proven
**interaction patterns** only, never another brand's assets, layout copies or copy text.
Mobbin was not usable (it needs a paid plan). Patterns below come from public knowledge of widely used apps.

| Pattern | Seen in | Apply to BUBU |
|---|---|---|
| Map-first home: the map fills the screen, one large "Where to?" sheet, 3 recent places under it | Uber, Bolt, Yango, Careem | Passenger home: put the map behind and a single sheet in front. Move service tiles (Rides, Delivery, Parcels) into one row of chips in the sheet, not a grid of cards |
| Fare offer with a big stepper and suggested values | inDrive | Confirm screen: keep the server estimate and show 3 quick chips (estimate, +10%, +20%) above the stepper. Show the minimum floor (50%) as a hint |
| Offer cards that stack and auto-expire with a visible thin timer bar | inDrive | Offers: keep one big "Accept for X" per card, put the timer bar at the card bottom, expired cards collapse |
| One status sheet during the trip with a single primary action and a progress line | Uber, Bolt | Tracking: a sheet with driver, car, plate, ETA. SOS chip and Share trip always visible; cancel behind a confirm |
| Large "Go online" toggle and one incoming-request card with a ring countdown | Uber Driver, Yango Pro | Driver home: the agents already did this; keep it |
| PIN handover card with large digits and a copy/share action | delivery apps | Done (6 digits) |
| Empty, loading and error states with skeleton shimmer, never a spinner alone | all | Use the de-blur and skeleton reveal from the splash brief |
| Women-only preference as a single clear toggle on the confirm screen, visible only when eligible | Careem (Captain Women), inDrive (some markets) | Show the toggle only for female passengers; explain the longer wait |
| Plain-language buttons, icons with labels, 56 dp primary, thumb zone | all | Already the rule; enforce in review |

Motion: bottom sheets use spring slide-ups, page transitions use a shared axis (forward = slide and fade),
lists cascade with a 60 ms stagger, everything respects reduced motion.
