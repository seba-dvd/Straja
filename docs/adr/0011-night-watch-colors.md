# ADR 0011: Night-watch colors in the dashboard

- **Status:** accepted
- **Date:** 2026-12-24

## Context
The dashboard was dark teal almost everywhere, so parts of the app looked the same and little drew the eye.

## Decision
- The look follows the name: a watch at night. Surfaces are night blue, and the lamp of the tower is amber.
- **Home shows the watchtower.** Sky and lamp follow the state of the network: calm, warning, offline or unknown.
- **Each part of the app has one color** (`--area` in `styles.css`), used in the menu, the page title and its charts.
- **Red, amber and green mean status.** Two areas come close: Incidents is red because it shows problems, and Home is
  amber like the lamp. All buttons and links share one blue.
- Color never stands alone: a word or an icon always says the same.

## Consequences
- Text and control colors were checked against WCAG AA in both themes. New colors need the same check.
- The scene pulses only while a device is offline, and not at all when the system asks for reduced motion.
