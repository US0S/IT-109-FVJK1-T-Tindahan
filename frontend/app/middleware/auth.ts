export default defineNuxtRouteMiddleware(async (to) => {
  const user = await useAuth().currentUser();
  if (!user) {
    return navigateTo({
      path: "/login",
      query: { redirect: to.fullPath },
    });
  }
});
