package com.campus.events.service;

import org.springframework.stereotype.Component;

@Component
public class TextSanitizer {
  public String plainText(String value) {
    if (value == null) return null;
    return value
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
      .replace("'", "&#x27;");
  }
}
