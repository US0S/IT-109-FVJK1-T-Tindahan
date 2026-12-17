package com.campus.events.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SupabaseObjectStorageService implements ObjectStorageService {
  private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
  private final String endpoint;
  private final String bucket;
  private final String accessKey;
  private final String publicBaseUrl;
  private final String provider;

  public SupabaseObjectStorageService(
    @Value("${object-storage.endpoint:}") String endpoint,
    @Value("${object-storage.bucket:event-assets}") String bucket,
    @Value("${object-storage.access-key:}") String accessKey,
    @Value("${object-storage.public-base-url:}") String publicBaseUrl,
    @Value("${object-storage.provider:supabase}") String provider
  ) {
    this.endpoint = endpoint.replaceAll("/+$", "");
    this.bucket = bucket;
    this.accessKey = accessKey;
    this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
    this.provider = provider;
  }

  @Override
  public String uploadPoster(MultipartFile file) {
    validate(file, false);
    return upload(file, "posters");
  }

  @Override
  public String uploadDocument(MultipartFile file) {
    validate(file, true);
    return upload(file, "endorsement-proofs");
  }

  @Override
  public void delete(String objectUrl) {
    if (objectUrl == null || objectUrl.isBlank()) return;
  }

  private void validate(MultipartFile file, boolean document) {
    if (file == null || file.isEmpty()) throw badRequest("A file is required");
    if (file.getSize() > 5 * 1024 * 1024) throw badRequest("Maximum file size is 5 MB");
    String type = file.getContentType();
    if (document) {
      if (!"application/pdf".equals(type) && !IMAGE_TYPES.contains(type)) {
        throw badRequest("Only PDF or approved image files are allowed");
      }
    } else if (!IMAGE_TYPES.contains(type)) {
      throw badRequest("Only JPEG, PNG, and WebP posters are allowed");
    }
  }

  private String upload(MultipartFile file, String folder) {
    if (!"supabase".equalsIgnoreCase(provider)
      || endpoint.isBlank()
      || accessKey.isBlank()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
        "Object storage is not configured");
    }
    String extension = switch (file.getContentType()) {
      case "image/jpeg" -> ".jpg";
      case "image/png" -> ".png";
      case "image/webp" -> ".webp";
      case "application/pdf" -> ".pdf";
      default -> "";
    };
    String objectName = folder + "/" + UUID.randomUUID() + extension;
    try {
      HttpResponse<String> response = HttpClient.newHttpClient().send(
        HttpRequest.newBuilder(URI.create(endpoint + "/storage/v1/object/" + bucket + "/" + objectName))
          .header("Authorization", "Bearer " + accessKey)
          .header("apikey", accessKey)
          .header("Content-Type", file.getContentType())
          .PUT(HttpRequest.BodyPublishers.ofByteArray(file.getBytes()))
          .build(),
        HttpResponse.BodyHandlers.ofString()
      );
      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Object storage upload failed");
      }
      if (!publicBaseUrl.isBlank()) {
        return publicBaseUrl + "/storage/v1/object/public/" + bucket + "/" + objectName;
      }
      return endpoint + "/storage/v1/object/public/" + bucket + "/" + objectName;
    } catch (ResponseStatusException exception) {
      throw exception;
    } catch (Exception exception) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Object storage upload failed");
    }
  }

  private ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }
}
