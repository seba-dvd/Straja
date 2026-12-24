import { Link, Route, Routes } from 'react-router';
import { Shell } from './components/Shell';
import { Empty } from './components/ui';
import { AssetPage } from './pages/AssetPage';
import { AssetsPage } from './pages/AssetsPage';
import { AttacksPage } from './pages/AttacksPage';
import { IncidentPage } from './pages/IncidentPage';
import { IncidentsPage } from './pages/IncidentsPage';
import { LookupPage } from './pages/LookupPage';
import { OverviewPage } from './pages/OverviewPage';

export function App() {
  return (
    <Shell>
      <Routes>
        <Route path="/" element={<OverviewPage />} />
        <Route path="/assets" element={<AssetsPage />} />
        <Route path="/assets/:id" element={<AssetPage />} />
        <Route path="/incidents" element={<IncidentsPage />} />
        <Route path="/incidents/:id" element={<IncidentPage />} />
        <Route path="/attacks" element={<AttacksPage />} />
        <Route path="/lookup" element={<LookupPage />} />
        <Route
          path="*"
          element={
            <Empty title="Page not found" action={<Link className="btn" to="/">Go home</Link>}>
              The address may be mistyped, or the page was moved.
            </Empty>
          }
        />
      </Routes>
    </Shell>
  );
}
