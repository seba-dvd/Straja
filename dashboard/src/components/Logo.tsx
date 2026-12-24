export const TOWER = {
  walls: 'M6 30V13h4v-3h3v3h6v-3h3v3h4v17z',
  door: 'M13 30v-6a3 3 0 0 1 6 0v6z',
};

/** A watchtower with its lamp lit. */
export function Logo() {
  return (
    <svg className="logo" viewBox="0 0 32 32" aria-hidden="true">
      <path d={TOWER.walls} fill="currentColor" />
      <path className="logo-door" d={TOWER.door} />
      <circle className="logo-lamp" cx="16" cy="5" r="3" />
    </svg>
  );
}
