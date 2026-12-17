import { roleHomeRoute } from "~/composables/useRoleNavigation";
import type { UserRole } from "~/types/api";

export default defineNuxtRouteMiddleware(async (to) => {
  const requiredRoles = to.meta.requiredRoles as UserRole[] | undefined;
  if (!requiredRoles?.length) return;

  const user = await useAuth().currentUser();
  if (!user) {
    return navigateTo({ path: "/login", query: { redirect: to.fullPath } });
  }
  if (!requiredRoles.includes(user.role)) {
    return navigateTo(roleHomeRoute(user.role), { replace: true });
  }
});
