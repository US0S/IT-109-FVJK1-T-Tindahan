import { getCspNonce } from "~/utils/cspNonce";

const API_URL =
  "https://www.google.com/recaptcha/api.js?onload=googleRecaptchaOnloadCallback&render=explicit";
const LOAD_TIMEOUT_MS = 15_000;

let apiPromise: Promise<GoogleRecaptcha> | undefined;

export function loadGoogleRecaptcha(): Promise<GoogleRecaptcha> {
  if (typeof window === "undefined" || typeof document === "undefined") {
    return Promise.reject(new Error("Google reCAPTCHA can only load in a browser."));
  }

  const existing = window.grecaptcha;
  if (existing && typeof existing.render === "function") {
    return Promise.resolve(existing);
  }
  if (apiPromise) return apiPromise;

  apiPromise = new Promise<GoogleRecaptcha>((resolve, reject) => {
    const script = document.createElement("script");
    let settled = false;
    const timeout = window.setTimeout(
      () => fail(new Error("Google reCAPTCHA timed out while loading.")),
      LOAD_TIMEOUT_MS,
    );

    function cleanup() {
      window.clearTimeout(timeout);
      delete window.googleRecaptchaOnloadCallback;
    }

    function fail(error: Error) {
      if (settled) return;
      settled = true;
      cleanup();
      script.remove();
      reject(error);
    }

    window.googleRecaptchaOnloadCallback = () => {
      if (settled) return;
      const recaptcha = window.grecaptcha;
      if (!recaptcha || typeof recaptcha.render !== "function") {
        fail(new Error("Google reCAPTCHA did not provide its v2 widget API."));
        return;
      }

      const resolveWhenReady = () => {
        if (settled) return;
        const readyRecaptcha = window.grecaptcha;
        if (!readyRecaptcha || typeof readyRecaptcha.render !== "function") {
          fail(new Error("Google reCAPTCHA is missing its v2 widget API."));
          return;
        }
        settled = true;
        cleanup();
        resolve(readyRecaptcha);
      };

      if (typeof recaptcha.ready === "function") {
        recaptcha.ready(resolveWhenReady);
      } else {
        resolveWhenReady();
      }
    };

    script.src = API_URL;
    script.async = true;
    script.defer = true;
    const nonce = getCspNonce();
    if (nonce) script.nonce = nonce;
    script.onerror = () => fail(new Error("Google reCAPTCHA could not be loaded."));
    document.head.appendChild(script);
  }).catch((error: unknown) => {
    apiPromise = undefined;
    throw error;
  });

  return apiPromise;
}
