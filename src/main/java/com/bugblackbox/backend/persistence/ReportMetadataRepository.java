package com.bugblackbox.backend.persistence;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportMetadataRepository extends JpaRepository<ReportMetadata, String> {
  List<ReportMetadata> findByExpiresAtBefore(Instant cutoff);
}
