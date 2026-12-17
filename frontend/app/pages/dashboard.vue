<script setup lang="ts">
import { roleHomeRoute } from "~/composables/useRoleNavigation";

definePageMeta({ middleware: "auth" });

const user = await useAuth().currentUser();
await navigateTo(roleHomeRoute(user?.role), { replace: true });
</script>
