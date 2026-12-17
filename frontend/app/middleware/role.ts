import type { UserRole } from "~/types/api";
import { roleHomeRoute } from "~/composables/useRoleNavigation";

export default defineNuxtRouteMiddleware(async (to) => {
  const auth = useAuth();
  const user = await auth.currentUser();
  const requiredRoles = to.meta.requiredRoles as UserRole[] | undefined;

  if (!user) return navigateTo("/login");
  if (requiredRoles?.length && !requiredRoles.includes(user.role)) {
    return navigateTo(roleHomeRoute(user.role), { replace: true });
  }
});
