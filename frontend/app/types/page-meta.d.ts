import type { UserRole } from "./api";

declare module "#app" {
  interface PageMeta {
    requiredRoles?: UserRole[];
  }
}

export {};
