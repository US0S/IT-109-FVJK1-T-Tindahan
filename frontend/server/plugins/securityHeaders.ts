import { randomBytes } from "node:crypto";

const scriptTags = ["head", "bodyPrepend", "body", "bodyAppend"] as const;

export default defineNitroPlugin((nitroApp) => {
  nitroApp.hooks.hook("render:html", (html, { event }) => {
    const nonce = randomBytes(18).toString("base64");
    const storageUrl = useRuntimeConfig(event).objectStorageUrl;
    const storageUri = storageUrl ? new URL(storageUrl) : undefined;
    if (storageUri && !["http:", "https:"].includes(storageUri.protocol)) {
      throw new Error("Object storage URL must use HTTP or HTTPS.");
    }
    const storageOrigin = storageUri?.origin || "";
    const imageSources = ["'self'", "data:", "https://www.gstatic.com", storageOrigin]
      .filter(Boolean)
      .join(" ");

    event.node.res.setHeader(
      "Content-Security-Policy",
      [
        "default-src 'self'",
        "base-uri 'self'",
        "object-src 'none'",
        "frame-ancestors 'none'",
        "form-action 'self'",
        `script-src 'self' 'nonce-${nonce}' https://www.google.com https://www.gstatic.com https://accounts.google.com`,
        "style-src 'self' 'unsafe-inline' https://accounts.google.com",
        `img-src ${imageSources}`,
        "font-src 'self' data: https://fonts.gstatic.com",
        "connect-src 'self' http://127.0.0.1:3002 http://localhost:3002 https://www.google.com https://www.gstatic.com https://accounts.google.com https://api.xendit.co",
        "frame-src 'self' https://www.google.com https://recaptcha.google.com https://accounts.google.com",
        "media-src 'self'",
      ].join("; "),
    );

    for (const section of scriptTags) {
      html[section] = html[section].map((chunk) =>
        chunk.replace(
          /<script(?=[\s>])(?![^>]*\bnonce\s*=)/gi,
          `<script nonce="${nonce}"`,
        ),
      );
    }
  });
});
