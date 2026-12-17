package com.campus.events.controller;

import com.campus.events.service.ObjectStorageService;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/uploads")
public class UploadController {
  private final ObjectStorageService storage;

  public UploadController(ObjectStorageService storage) {
    this.storage = storage;
  }

  @PostMapping("/poster")
  @PreAuthorize("hasAnyRole('EVENT_ORGANIZER','SUPER_ADMIN')")
  public Map<String, String> poster(@RequestParam("file") MultipartFile file) {
    return Map.of("url", storage.uploadPoster(file));
  }

  @PostMapping("/endorsement-proof")
  @PreAuthorize("hasAnyRole('ATTENDEE','EVENT_ORGANIZER','SUPER_ADMIN')")
  public Map<String, String> endorsementProof(@RequestParam("file") MultipartFile file) {
    return Map.of("url", storage.uploadDocument(file));
  }
}
