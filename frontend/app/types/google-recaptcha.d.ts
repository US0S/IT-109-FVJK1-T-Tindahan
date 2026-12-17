interface GoogleRecaptcha {
  ready?(callback: () => void): void;
  render(
    container: string | HTMLElement,
    options: {
      sitekey: string;
      callback: (token: string) => void;
      "expired-callback"?: () => void;
      "error-callback"?: () => void;
    },
  ): number;
  reset(widgetId?: number): void;
}

interface Window {
  grecaptcha?: GoogleRecaptcha;
  googleRecaptchaOnloadCallback?: () => void;
}
