import { Fingerprint, House, Server, Siren, Swords } from 'lucide-react';

/** The parts of the app. Each has one color (styles.css, --area) in the menu, its page title and its charts. */
export const AREAS = {
  home: { path: '/', name: 'Home', icon: House },
  devices: { path: '/assets', name: 'Devices', icon: Server },
  incidents: { path: '/incidents', name: 'Incidents', icon: Siren },
  attacks: { path: '/attacks', name: 'Attacks', icon: Swords },
  lookup: { path: '/lookup', name: 'IP lookup', icon: Fingerprint },
} as const;

export type Area = keyof typeof AREAS;
export const AREA_NAMES = Object.keys(AREAS) as Area[];

export const areaOf = (pathname: string): Area =>
  AREA_NAMES.find((area) => area !== 'home' && pathname.startsWith(AREAS[area].path)) ?? 'home';
