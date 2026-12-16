package com.campus.events.controller;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/reference/psgc")
@PreAuthorize("isAuthenticated()")
public class PsgcReferenceController {
  private static final Duration CACHE_TTL = Duration.ofHours(12);
  private static final int MAX_CACHE_ENTRIES = 512;
  private static final ParameterizedTypeReference<List<Area>> AREA_LIST =
    new ParameterizedTypeReference<>() {};

  private final RestClient client;
  private final ConcurrentMap<String, CachedAreas> cache = new ConcurrentHashMap<>();

  public PsgcReferenceController(
    @Value("${app.psgc.base-url:https://psgc.gitlab.io/api}") String baseUrl
  ) {
    this.client = RestClient.builder().baseUrl(baseUrl).build();
  }

  @GetMapping("/regions")
  public List<Area> regions() {
    return fetch("regions", "/regions/");
  }

  @GetMapping("/regions/{code}/provinces")
  public List<Area> provinces(@PathVariable String code) {
    validateCode(code);
    return fetch("region:" + code, "/regions/{code}/provinces/", code);
  }

  @GetMapping("/regions/{code}/cities-municipalities")
  public List<Area> citiesInRegion(@PathVariable String code) {
    validateCode(code);
    return fetch("region-cities:" + code, "/regions/{code}/cities-municipalities/", code);
  }

  @GetMapping("/provinces/{code}/cities-municipalities")
  public List<Area> cities(@PathVariable String code) {
    validateCode(code);
    return fetch("province:" + code, "/provinces/{code}/cities-municipalities/", code);
  }

  @GetMapping("/cities-municipalities/{code}/barangays")
  public List<Area> barangays(@PathVariable String code) {
    validateCode(code);
    return fetch("city:" + code, "/cities-municipalities/{code}/barangays/", code);
  }

  private List<Area> fetch(String key, String path, Object... uriVariables) {
    CachedAreas cached = cache.get(key);
    if (cached != null && cached.expiresAt().isAfter(Instant.now())) return cached.areas();
    try {
      List<Area> areas = client.get()
        .uri(path, uriVariables)
        .retrieve()
        .body(AREA_LIST);
      if (areas == null) {
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "PSGC address service returned no data");
      }
      if (cache.size() >= MAX_CACHE_ENTRIES) cache.clear();
      cache.put(key, new CachedAreas(List.copyOf(areas), Instant.now().plus(CACHE_TTL)));
      return areas;
    } catch (RestClientException exception) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "PSGC address service is unavailable");
    }
  }

  private void validateCode(String code) {
    if (code.length() != 9 || !code.chars().allMatch(Character::isDigit)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid PSGC code");
    }
  }

  public record Area(String code, String name) {}
  private record CachedAreas(List<Area> areas, Instant expiresAt) {}
}
