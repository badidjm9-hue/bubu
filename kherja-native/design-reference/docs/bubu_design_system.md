---
name: "BUBU — Soft 3D Glassmorphism"
description: "Apple-inspired soft 3D realism and frosted glassmorphism design system for BUBU Passenger, Driver, and Admin platforms."
---

## Overview

BUBU is a multi-sided transportation, ride-hailing, delivery, parcel, and business services platform operating across Arabic (RTL), French, and English. The visual language pairs Apple-inspired soft 3D realism with frosted glassmorphism: translucent white cards over cool, softly lit `#F7F8FC` and `#EAF1FF` ambient canvases, grounded by high-contrast `#101A3C` Dark Navy typography and decisive `#075BFF` BUBU Blue and `#85003F` BUBU Burgundy actions.

## Colors

BUBU's palette centers on **BUBU Blue (`#075BFF`)** for primary actions and active navigation, **BUBU Burgundy (`#85003F`)** for secondary brand moments, fare-request CTAs, and courier badges, **White (`#FFFFFF`)** for dominant frosted surfaces, and **Dark Navy (`#101A3C`)** for high-contrast text and Admin sidebar navigation.

- **BUBU Blue (`#075BFF`)**: Primary action color, active states, route lines, and wallet highlights.
- **BUBU Burgundy (`#85003F`)**: Secondary brand color, delivery accents, and request confirmation CTAs.
- **Background (`#F7F8FC`) & Light Blue (`#EAF1FF`)**: Soft ambient canvas tones that let translucent white glass cards float cleanly.
- **Light Burgundy (`#F9EAF1`)**: Soft tint for decline actions, parcel accents, and secondary badges.
- **Dark Navy (`#101A3C`)**: Primary text, headings, and Admin control-center sidebar.

```yaml
colors:
  aqua-splash: "#00B4D8"
  on-aqua-splash: "#003642"
  bubu-blue: "#00677D"
  bubu-burgundy: "#914D00"
  bubu-white: "#FFFFFF"
  bubu-bg: "#F5FAFD"
  dark-navy: "#001F27"
  light-blue: "#DBF5FF"
  light-burgundy: "#FFEDE3"
  on-light-blue: "#003642"
  on-light-burgundy: "#5D2F00"
  success: "#15803D"
  on-success: "#FFFFFF"
  success-container: "#DCFCE7"
  on-success-container: "#14532D"
  warning: "#B45309"
  on-warning: "#FFFFFF"
  warning-container: "#FEF3C7"
  on-warning-container: "#78350F"
  error: "#BA1A1A"
  on-error: "#FFFFFF"
  error-container: "#FFDAD6"
  on-error-container: "#93000A"
  light:
    primary: "#00677D"
    on-primary: "#FFFFFF"
    primary-container: "#00B4D8"
    on-primary-container: "#003642"
    secondary: "#396472"
    on-secondary: "#FFFFFF"
    secondary-container: "#BAE7F7"
    on-secondary-container: "#003642"
    background: "#F5FAFD"
    on-background: "#171C1F"
    surface: "#FFFFFF"
    on-surface: "#171C1F"
    surface-container-low: "#EFF4F7"
    surface-container: "#DBF5FF"
    surface-container-high: "#B3EBFF"
    on-surface-variant: "#3D494D"
    outline: "#6D797E"
    outline-variant: "#BCC9CE"
  dark:
    primary: "#4CD6FB"
    on-primary: "#003642"
    primary-container: "#00B4D8"
    on-primary-container: "#001F27"
    secondary: "#A1CDDD"
    on-secondary: "#003642"
    secondary-container: "#1E4C5A"
    on-secondary-container: "#DBF5FF"
    background: "#001F27"
    on-background: "#DBF5FF"
    surface: "#002B36"
    on-surface: "#FFFFFF"
    surface-container-low: "#00242D"
    surface-container: "#003642"
    surface-container-high: "#004E5F"
    on-surface-variant: "#BCC9CE"
    outline: "#6D797E"
    outline-variant: "#3D494D"
```

## Typography

BUBU uses **Instrument Sans** for crisp geometric display and page headings, **Plus Jakarta Sans** for clean, highly legible UI body copy, labels, and controls across Latin (English/French) interfaces, and **Red Hat Mono** for tabular ride IDs, PIN codes, and financial references. For Arabic (`dir="rtl"`) views, pair with `Cairo` or `IBM Plex Sans Arabic` fallback while preserving identical scale steps, `tabular-nums` for DZD prices, and mirrored directional spacing.

```yaml
typography:
  display-lg:
    fontFamily: "Instrument Sans"
    fontSize: 40px
    fontWeight: 700
    lineHeight: 48px
    letterSpacing: -0.75px
  display-lg-mobile:
    fontFamily: "Instrument Sans"
    fontSize: 30px
    fontWeight: 700
    lineHeight: 36px
    letterSpacing: -0.5px
  headline-lg:
    fontFamily: "Instrument Sans"
    fontSize: 28px
    fontWeight: 700
    lineHeight: 34px
    letterSpacing: -0.4px
  headline-md:
    fontFamily: "Instrument Sans"
    fontSize: 22px
    fontWeight: 700
    lineHeight: 28px
    letterSpacing: -0.25px
  headline-sm:
    fontFamily: "Instrument Sans"
    fontSize: 18px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: -0.15px
  body-lg:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 16px
    fontWeight: 500
    lineHeight: 24px
    letterSpacing: 0px
  body-md:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0px
  body-sm:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 12px
    fontWeight: 400
    lineHeight: 16px
    letterSpacing: 0.1px
  label-lg:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0.1px
  label-md:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 12px
    fontWeight: 600
    lineHeight: 16px
    letterSpacing: 0.2px
  label-sm:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 11px
    fontWeight: 600
    lineHeight: 14px
    letterSpacing: 0.3px
  mono-md:
    fontFamily: "Red Hat Mono"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0.5px
```

## Layout & Spacing

Mobile screens (Passenger & Driver) target a `390px` viewport with `16px` horizontal page margins, `12px–16px` card gutters, and a floating glass bottom navigation bar anchored with safe-area bottom clearance. The Admin Dashboard targets a `1280px+` desktop-first grid with a persistent `240px` Dark Navy sidebar, a sticky glass top bar, and a 12-column fluid main grid (`24px` gutters) that collapses cleanly to single-column cards on tablet and mobile.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 16px
  gutter-lg: 24px
  gutter-xl: 32px
  section: 24px
  page-margin: 16px
```

## Elevation & Depth

BUBU conveys hierarchy through **frosted glassmorphism** (`backdrop-blur-xl` over translucent white `bg-light-surface/80` or `bg-light-surface/90`), crisp `1px` inner-highlight borders (`border-bubu-white/80` or `border-light-outline-variant/40`), and soft blue-tinted ambient shadows (`shadow-[0_12px_32px_-8px_rgba(7,91,255,0.12)]` or `shadow-[0_10px_30px_-10px_rgba(16,26,60,0.08)]`). Avoid heavy black drop shadows or flat unlayered boxes.

## Shapes

Generous, Apple-inspired continuous curves unify all three apps: large `24px` (`rounded-xl`) cards and bottom sheets, `16px` (`rounded-lg`) service tiles and inputs, `12px` (`rounded-md`) nested icon containers, and `9999px` (`rounded-full`) pill CTAs, status badges, and avatars.

```yaml
rounded:
  sm: 8px
  DEFAULT: 12px
  md: 16px
  lg: 20px
  xl: 24px
  full: 9999px
```

## Motion & Micro-interaction

Motion is fluid, spring-inspired, and purposeful. Button presses scale down subtly (`scale-[0.98]`), bottom sheets and modals decelerate smoothly into place, and active tab indicators glide horizontally. Only animate `transform`, `opacity`, and color; respect `prefers-reduced-motion`.

```yaml
motion:
  state-change:
    duration: 150ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 280ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  surface-exit:
    duration: 180ms
    delay: 0ms
    timingFunction: cubic-bezier(0.3, 0, 1, 1)
```

## Voice & Content Strategy

Copy is warm, direct, and action-oriented in English, French, and Arabic. Buttons use clear verb phrases (`Book a Ride`, `Request Ride`, `Send Parcel`, `Go Online`, `Verify PIN`) rather than generic `Submit` or `OK`. Currency is always formatted with `tabular-nums` and the `DZD` suffix (`850 DZD`, `3,250 DZD`). Empty, loading, and error states clearly explain what happened and offer one immediate next step.

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Badge** → `@components/badge.html` — `badge-numeric`, `badge-dot`
- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Input Field** → `@components/input-field.html` — `input-field-text`, `input-field-icon`
- **Table** → `@components/table.html` — `table-standard`, `table-interactive`, `table-selectable`
