import { TOWER } from './Logo';

const STARS = [
  [36, 60, 1.4], [92, 138, 1], [150, 44, 1.8], [214, 104, 1.1], [262, 30, 1.3], [322, 76, 1.9], [372, 22, 1.1],
  [470, 48, 1.5], [524, 92, 1], [566, 28, 1.9], [612, 70, 1.2], [300, -60, 1.6], [360, -120, 1.2], [452, -84, 1.9],
  [540, -40, 1.3], [576, -140, 1.5], [404, -30, 1],
] as const;

/**
 * The watchtower at night. The lamp shows the state of the network: warm while all is well, red when a device is
 * offline, dark when nothing is known. Decoration only: the words next to it say the same.
 */
export function WatchScene({ tone, tall }: { tone: string; tall?: boolean }) {
  return (
    <svg
      className={`scene scene-${tone}`} aria-hidden="true"
      viewBox={tall ? '270 -180 320 540' : '0 0 640 360'} preserveAspectRatio={tall ? 'xMidYMax slice' : 'xMaxYMax meet'}
    >
      <defs>
        <radialGradient id="beam" gradientUnits="userSpaceOnUse" cx="430" cy="165" r="330">
          <stop className="scene-light" offset="0" stopOpacity="0.55" />
          <stop className="scene-light" offset="1" stopOpacity="0" />
        </radialGradient>
        <radialGradient id="glow" gradientUnits="userSpaceOnUse" cx="430" cy="165" r="86">
          <stop className="scene-light" offset="0.2" stopOpacity="0.6" />
          <stop className="scene-light" offset="1" stopOpacity="0" />
        </radialGradient>
      </defs>
      <g className="scene-stars">{STARS.map(([x, y, r]) => <circle key={`${x}`} cx={x} cy={y} r={r} />)}</g>
      <path className="scene-far" d="M0 360C160 352 230 262 360 270S560 226 640 246V360Z" />
      <g className="scene-beams">
        <path fill="url(#beam)" d="M430 158L80 40V176L430 172Z" />
        <path fill="url(#beam)" d="M430 158L760 60V190L430 172Z" />
        <circle fill="url(#glow)" cx="430" cy="165" r="86" />
      </g>
      <g transform="translate(318 130) scale(7)">
        <path className="scene-tower" d={TOWER.walls} />
        <path className="scene-lamp" d={TOWER.door} />
      </g>
      <circle className="scene-lamp" cx="430" cy="165" r="21" />
      <path className="scene-near" d="M40 360C200 352 320 332 430 334S600 322 640 316V360Z" />
    </svg>
  );
}
