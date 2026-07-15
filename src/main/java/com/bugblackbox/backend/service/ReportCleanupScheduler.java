package com.bugblackbox.backend.service;

import com.bugblackbox.backend.config.ReportProperties;
import com.bugblackbox.backend.persistence.ReportMetadata;
import com.bugblackbox.backend.persistence.ReportMetadataRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ReportCleanupScheduler {
  private final ReportProperties properties;
  private final ReportMetadataRepository repository;
  private final ReportStorageService storageService;
  private final Clock clock;

  public ReportCleanupScheduler(
      ReportProperties properties,
      ReportMetadataRepository repository,
      ReportStorageService storageService,
      Clock clock
  ) {
    this.properties = properties;
    this.repository = repository;
    this.storageService = storageService;
    this.clock = clock;
  }

  @Scheduled(fixedDelayString = "${report.cleanup.fixed-delay-ms:86400000}")
  @Transactional
  public void deleteExpiredReports() {
    if (!properties.cleanup().enabled()) {
      return;
    }

    List<ReportMetadata> expiredReports = repository.findByExpiresAtBefore(Instant.now(clock));
    for (ReportMetadata report : expiredReports) {
      storageService.delete(report.getStoragePath());
      repository.delete(report);
    }
  }
}
