import type { AuthResponse, User } from "~/types/api";
import { apiStatus, useApi } from "~/composables/useApi";

interface LoginRequest {
  email: string;
  password: string;
  captchaToken?: string;
}

interface RegisterRequest extends LoginRequest {
  username: string;
  role: "ATTENDEE" | "EVENT_ORGANIZER";
}

interface GoogleAuthResponse extends AuthResponse {}

export function useAuth() {
  const user = useState<User | null>("auth-user", () => null);
  const initialized = useState<boolean>("auth-initialized", () => false);
  const api = useApi();

  async function currentUser(): Promise<User | null> {
    if (initialized.value) return user.value;
    try {
      const response = await api.request<{ user: User }>("/api/me");
      user.value = response.user;
      initialized.value = true;
    } catch (error) {
      if (apiStatus(error) !== 401) throw error;
      user.value = null;
      initialized.value = true;
    }
    return user.value;
  }

  async function login(credentials: LoginRequest): Promise<User> {
    const response = await api.request<AuthResponse>("/api/auth/login", {
      method: "POST",
      body: credentials,
    });
    user.value = response.user;
    initialized.value = true;
    return response.user;
  }

  async function register(payload: RegisterRequest): Promise<void> {
    await api.request("/api/auth/register", {
      method: "POST",
      body: payload,
    });
  }

  async function googleLogin(idToken: string): Promise<User> {
    const response = await api.request<GoogleAuthResponse>("/api/auth/google", {
      method: "POST",
      body: { idToken },
    });
    user.value = response.user;
    initialized.value = true;
    return response.user;
  }

  async function verifyEmail(token: string): Promise<{ message: string }> {
    return api.request<{ message: string }>("/api/auth/verify-email", {
      method: "POST",
      body: { token },
    });
  }

  async function resendVerification(email: string): Promise<{ message: string }> {
    return api.request<{ message: string }>("/api/auth/resend-verification", {
      method: "POST",
      body: { email },
    });
  }

  async function logout(): Promise<void> {
    await api.request("/api/auth/logout", { method: "POST" });
    clearLocalSession();
  }

  function clearLocalSession(): void {
    user.value = null;
    initialized.value = true;
  }

  return {
    user,
    currentUser,
    login,
    register,
    googleLogin,
    verifyEmail,
    resendVerification,
    logout,
    clearLocalSession,
  };
}
