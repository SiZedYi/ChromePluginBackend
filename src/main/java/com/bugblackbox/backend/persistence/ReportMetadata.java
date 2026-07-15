package com.bugblackbox.backend.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "report_metadata")
public class ReportMetadata {
  @Id
  @Column(name = "share_id", length = 12, nullable = false)
  private String shareId;

  @Column(name = "root_url", nullable = false, columnDefinition = "TEXT")
  private String rootUrl;

  @Column(name = "version", length = 16, nullable = false)
  private String version;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(name = "storage_path", nullable = false, columnDefinition = "TEXT")
  private String storagePath;

  @Column(name = "ip_address", length = 128)
  private String ipAddress;

  protected ReportMetadata() {
  }

  public ReportMetadata(
      String shareId,
      String rootUrl,
      String version,
      Instant createdAt,
      Instant expiresAt,
      String storagePath,
      String ipAddress
  ) {
    this.shareId = shareId;
    this.rootUrl = rootUrl;
    this.version = version;
    this.createdAt = createdAt;
    this.expiresAt = expiresAt;
    this.storagePath = storagePath;
    this.ipAddress = ipAddress;
  }

  public String getShareId() {
    return shareId;
  }

  public String getRootUrl() {
    return rootUrl;
  }

  public String getVersion() {
    return version;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getExpiresAt() {
    return expiresAt;
  }

  public String getStoragePath() {
    return storagePath;
  }

  public String getIpAddress() {
    return ipAddress;
  }
}
