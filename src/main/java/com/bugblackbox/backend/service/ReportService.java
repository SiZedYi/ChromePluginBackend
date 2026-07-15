package com.bugblackbox.backend.service;

import com.bugblackbox.backend.config.ReportProperties;
import com.bugblackbox.backend.persistence.ReportMetadata;
import com.bugblackbox.backend.persistence.ReportMetadataRepository;
import com.bugblackbox.backend.service.ReportValidator.ValidReport;
import com.bugblackbox.backend.service.dto.ReportFetchResponse;
import com.bugblackbox.backend.service.dto.ReportUploadResponse;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {
  private static final Pattern SHARE_ID_PATTERN = Pattern.compile("^[A-Za-z0-9]{12}$");
  private final ReportMetadataRepository repository;
  private final ReportStorageService storageService;
  private final ReportPayloadCodec payloadCodec;
  private final ReportValidator validator;
  private final ShareIdGenerator shareIdGenerator;
  private final ReportProperties properties;
  private final Clock clock;

  public ReportService(
      ReportMetadataRepository repository,
      ReportStorageService storageService,
      ReportPayloadCodec payloadCodec,
      ReportValidator validator,
      ShareIdGenerator shareIdGenerator,
      ReportProperties properties,
      Clock clock
  ) {
    this.repository = repository;
    this.storageService = storageService;
    this.payloadCodec = payloadCodec;
    this.validator = validator;
    this.shareIdGenerator = shareIdGenerator;
    this.properties = properties;
    this.clock = clock;
  }

  @Transactional
  public ReportUploadResponse upload(byte[] compressedBytes, String ipAddress) {
    if (compressedBytes == null || compressedBytes.length == 0) {
      throw ApiException.badRequest("Request body must contain gzip-compressed report JSON.");
    }
    if (compressedBytes.length > properties.upload().maxCompressedBytes()) {
      throw ApiException.tooLarge("Compressed report exceeds the configured size limit.");
    }

    byte[] decompressedBytes = payloadCodec.decompress(compressedBytes, properties.upload().maxDecompressedBytes());
    JsonNode report = payloadCodec.parseJson(decompressedBytes);
    ValidReport validReport = validator.validate(report);

    String shareId = generateUniqueShareId();
    Path storagePath = storageService.write(shareId, compressedBytes);
    Instant createdAt = Instant.now(clock).truncatedTo(ChronoUnit.MILLIS);
    Instant expiresAt = createdAt.plus(properties.retention().days(), ChronoUnit.DAYS);

    ReportMetadata metadata = new ReportMetadata(
        shareId,
        validReport.rootUrl(),
        validReport.version(),
        createdAt,
        expiresAt,
        storagePath.toString(),
        truncateIpAddress(ipAddress)
    );

    try {
      repository.saveAndFlush(metadata);
    } catch (RuntimeException exception) {
      storageService.deleteIfExists(storagePath);
      throw exception;
    }

    return new ReportUploadResponse(
        shareId,
        viewerUrl(shareId),
        expiresAt
    );
  }

  @Transactional(readOnly = true)
  public ReportFetchResponse get(String shareId) {
    if (!SHARE_ID_PATTERN.matcher(shareId).matches()) {
      throw ApiException.badRequest("shareId must be exactly 12 alphanumeric characters.");
    }

    ReportMetadata metadata = repository.findById(shareId)
        .orElseThrow(() -> ApiException.notFound("Report was not found."));
    if (!metadata.getExpiresAt().isAfter(Instant.now(clock))) {
      throw ApiException.notFound("Report was not found.");
    }

    byte[] compressedBytes = storageService.read(metadata.getStoragePath());
    byte[] decompressedBytes = payloadCodec.decompress(compressedBytes, properties.upload().maxDecompressedBytes());
    JsonNode report = payloadCodec.parseJson(decompressedBytes);

    return new ReportFetchResponse(
        metadata.getShareId(),
        metadata.getRootUrl(),
        metadata.getVersion(),
        metadata.getCreatedAt(),
        metadata.getExpiresAt(),
        report
    );
  }

  private String generateUniqueShareId() {
    for (int attempt = 0; attempt < 10; attempt += 1) {
      String shareId = shareIdGenerator.generate();
      if (!repository.existsById(shareId)) {
        return shareId;
      }
    }
    throw ApiException.storage("Could not allocate a unique share id.");
  }

  private String viewerUrl(String shareId) {
    String basePath = properties.viewer().basePath();
    if (basePath.endsWith("/")) {
      return basePath + shareId;
    }
    return basePath + "/" + shareId;
  }

  private String truncateIpAddress(String ipAddress) {
    if (ipAddress == null) {
      return null;
    }
    return ipAddress.length() <= 128 ? ipAddress : ipAddress.substring(0, 128);
  }
}
