package com.campus.events.service;

import org.springframework.web.multipart.MultipartFile;

public interface ObjectStorageService {
  String uploadPoster(MultipartFile file);
  String uploadDocument(MultipartFile file);
  void delete(String objectUrl);
}
