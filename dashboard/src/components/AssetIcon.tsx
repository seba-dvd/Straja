import { Cloud, Cpu, Globe, Router, Server } from 'lucide-react';
import type { AssetType } from '../api/types';

const ICONS = { SERVER: Server, WEBSITE: Globe, ROUTER: Router, IOT: Cpu, VM: Cloud };

export function AssetIcon({ type }: { type: AssetType }) {
  const Icon = ICONS[type];
  return <span className="asset-icon"><Icon aria-hidden="true" /></span>;
}
