package com.bugblackbox.backend.config;

import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "report")
public record ReportProperties(
    Storage storage,
    Upload upload,
    Retention retention,
    Cleanup cleanup,
    Viewer viewer
) {
  public ReportProperties {
    storage = storage == null ? new Storage(Path.of("./data/reports")) : storage;
    upload = upload == null ? new Upload(10_485_760L, 26_214_400L) : upload;
    retention = retention == null ? new Retention(30) : retention;
    cleanup = cleanup == null ? new Cleanup(true, 86_400_000L) : cleanup;
    viewer = viewer == null ? new Viewer("/reports") : viewer;
  }

  public record Storage(Path baseDir) {
  }

  public record Upload(long maxCompressedBytes, long maxDecompressedBytes) {
  }

  public record Retention(long days) {
  }

  public record Cleanup(boolean enabled, long fixedDelayMs) {
  }

  public record Viewer(String basePath) {
  }
}
