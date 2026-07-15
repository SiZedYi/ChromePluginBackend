package com.bugblackbox.backend.service;

import com.bugblackbox.backend.config.ReportProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.stereotype.Service;

@Service
public class ReportStorageService {
  private final ReportProperties properties;

  public ReportStorageService(ReportProperties properties) {
    this.properties = properties;
  }

  public Path write(String shareId, byte[] compressedBytes) {
    Path path = pathForShareId(shareId);
    try {
      Files.createDirectories(path.getParent());
      Files.write(path, compressedBytes);
      return path;
    } catch (IOException exception) {
      throw ApiException.storage("Report payload could not be stored.");
    }
  }

  public byte[] read(String storagePath) {
    try {
      return Files.readAllBytes(Path.of(storagePath));
    } catch (IOException exception) {
      throw ApiException.storage("Stored report payload could not be read.");
    }
  }

  public void delete(String storagePath) {
    try {
      Files.deleteIfExists(Path.of(storagePath));
    } catch (IOException exception) {
      throw ApiException.storage("Stored report payload could not be deleted.");
    }
  }

  public void deleteIfExists(Path storagePath) {
    try {
      Files.deleteIfExists(storagePath);
    } catch (IOException ignored) {
    }
  }

  private Path pathForShareId(String shareId) {
    String prefix = shareId.substring(0, 2);
    return properties.storage().baseDir()
        .resolve(prefix)
        .resolve(shareId + ".json.gz")
        .normalize();
  }
}
