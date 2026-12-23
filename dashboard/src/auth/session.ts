import { useAuth } from 'react-oidc-context';
import { atLeast, roleFromToken } from './roles';

export function useSession() {
  const { user } = useAuth();
  const role = roleFromToken(user?.access_token);
  return {
    username: user?.profile.preferred_username ?? 'user',
    role,
    canEdit: atLeast(role, 'ANALYST'),
    canDelete: atLeast(role, 'ADMIN'),
  };
}
