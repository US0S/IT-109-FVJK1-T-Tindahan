package com.campus.events.model;

import jakarta.persistence.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class User {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(unique = true, nullable = false, length = 20)
  private String username;

  @Column(unique = true, nullable = true, length = 150)
  private String email;

  @Column(nullable = false)
  @JsonIgnore
  private String password;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Role role = Role.ATTENDEE;

  private String fullName;
  private String mobileNumber;
  private String regionCode;
  private String regionName;
  private String provinceCode;
  private String provinceName;
  private String cityCode;
  private String cityName;
  private String barangayCode;
  private String barangayName;
  private boolean active = true;
  @Column(nullable = false)
  private boolean emailVerified = true;
  @Column(nullable = false)
  private boolean hasLocalPassword = true;
  @Column(nullable = false)
  private int tokenVersion = 0;

  @Column(updatable = false)
  private Instant createdAt = Instant.now();
  private Instant updatedAt = Instant.now();

  public UUID getId() { return id; }
  public void setId(UUID id) { this.id = id; }
  public String getUsername() { return username; }
  public void setUsername(String username) { this.username = username; }
  public String getEmail() { return email; }
  public void setEmail(String email) { this.email = email; }
  public String getPassword() { return password; }
  public void setPassword(String password) { this.password = password; }
  public Role getRole() { return role; }
  public void setRole(Role role) { this.role = role; }
  public String getFullName() { return fullName; }
  public void setFullName(String fullName) { this.fullName = fullName; }
  public boolean isActive() { return active; }
  public void setActive(boolean active) { this.active = active; }
  public boolean isEmailVerified() { return emailVerified; }
  public void setEmailVerified(boolean emailVerified) { this.emailVerified = emailVerified; }
  public boolean hasLocalPassword() { return hasLocalPassword; }
  public void setHasLocalPassword(boolean hasLocalPassword) { this.hasLocalPassword = hasLocalPassword; }
  public int getTokenVersion() { return tokenVersion; }
  public void setTokenVersion(int tokenVersion) { this.tokenVersion = tokenVersion; }
  public String getMobileNumber() { return mobileNumber; }
  public void setMobileNumber(String mobileNumber) { this.mobileNumber = mobileNumber; }
  public String getRegionCode() { return regionCode; }
  public void setRegionCode(String regionCode) { this.regionCode = regionCode; }
  public String getRegionName() { return regionName; }
  public void setRegionName(String regionName) { this.regionName = regionName; }
  public String getProvinceCode() { return provinceCode; }
  public void setProvinceCode(String provinceCode) { this.provinceCode = provinceCode; }
  public String getProvinceName() { return provinceName; }
  public void setProvinceName(String provinceName) { this.provinceName = provinceName; }
  public String getCityCode() { return cityCode; }
  public void setCityCode(String cityCode) { this.cityCode = cityCode; }
  public String getCityName() { return cityName; }
  public void setCityName(String cityName) { this.cityName = cityName; }
  public String getBarangayCode() { return barangayCode; }
  public void setBarangayCode(String barangayCode) { this.barangayCode = barangayCode; }
  public String getBarangayName() { return barangayName; }
  public void setBarangayName(String barangayName) { this.barangayName = barangayName; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
  public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
