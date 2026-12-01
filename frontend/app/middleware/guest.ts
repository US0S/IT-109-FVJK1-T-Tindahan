export default defineNuxtRouteMiddleware(async () => {
  const user = await useAuth().currentUser();
  if (user) return navigateTo("/dashboard");
});
