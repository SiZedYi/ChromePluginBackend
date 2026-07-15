package com.bugblackbox.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bugblackbox.backend.persistence.ReportMetadata;
import com.bugblackbox.backend.persistence.ReportMetadataRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReportApiContractTest {
  private static final Path STORAGE_ROOT = Path.of("target/test-data/reports");

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper objectMapper;

  @Autowired
  private ReportMetadataRepository repository;

  @BeforeEach
  void resetState() throws IOException {
    repository.deleteAll();
    deleteRecursively(STORAGE_ROOT);
  }

  @Test
  void validUploadAcceptsGzippedContractFixture() throws Exception {
    MvcResult result = uploadFixture()
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.shareId").isString())
        .andExpect(jsonPath("$.url").isString())
        .andExpect(jsonPath("$.expiresAt").isString())
        .andReturn();

    JsonNode response = objectMapper.readTree(result.getResponse().getContentAsByteArray());
    String shareId = response.path("shareId").asText();
    assertThat(shareId).matches("[A-Za-z0-9]{12}");
    assertThat(response.path("url").asText()).isEqualTo("/reports/" + shareId);
  }

  @Test
  void invalidGzipReturnsBadRequest() throws Exception {
    mockMvc.perform(post("/api/reports")
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .content("not gzip".getBytes()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("INVALID_REPORT"));
  }

  @Test
  void unknownGetReturnsNotFound() throws Exception {
    mockMvc.perform(get("/api/reports/Abc123Def456"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").value("REPORT_NOT_FOUND"));
  }

  @Test
  void existingGetReturnsStoredDecompressedReport() throws Exception {
    String shareId = uploadAndReadShareId();

    mockMvc.perform(get("/api/reports/{shareId}", shareId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.shareId").value(shareId))
        .andExpect(jsonPath("$.rootUrl").value("https://example.test/checkout"))
        .andExpect(jsonPath("$.version").value("3"))
        .andExpect(jsonPath("$.report.version").value(3))
        .andExpect(jsonPath("$.report.summary.totalEvents").value(6));
  }

  @Test
  void invalidShareIdFormatReturnsBadRequest() throws Exception {
    mockMvc.perform(get("/api/reports/not-a-valid-id"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("INVALID_REPORT"));
  }

  @Test
  void uploadStoresOriginalCompressedBytesInShardedPath() throws Exception {
    byte[] fixture = fixtureGzip();
    String shareId = uploadAndReadShareId();

    ReportMetadata metadata = repository.findById(shareId).orElseThrow();
    Path storedPath = Path.of(metadata.getStoragePath());

    assertThat(storedPath.getFileName().toString()).isEqualTo(shareId + ".json.gz");
    assertThat(storedPath.getParent().getFileName().toString()).isEqualTo(shareId.substring(0, 2));
    assertThat(Files.readAllBytes(storedPath)).isEqualTo(fixture);
    assertThat(metadata.getRootUrl()).isEqualTo("https://example.test/checkout");
    assertThat(metadata.getVersion()).isEqualTo("3");
    assertThat(metadata.getIpAddress()).isEqualTo("203.0.113.10");
  }

  private org.springframework.test.web.servlet.ResultActions uploadFixture() throws Exception {
    return mockMvc.perform(post("/api/reports")
        .contentType(MediaType.APPLICATION_OCTET_STREAM)
        .header("X-Forwarded-For", "203.0.113.10, 10.0.0.2")
        .content(fixtureGzip()));
  }

  private String uploadAndReadShareId() throws Exception {
    MvcResult result = uploadFixture().andExpect(status().isCreated()).andReturn();
    return objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("shareId").asText();
  }

  private byte[] fixtureGzip() throws IOException {
    Path fixture = Path.of("fixtures/reports/valid-report-v3.json.gz");
    return Files.readAllBytes(fixture);
  }

  private void deleteRecursively(Path root) throws IOException {
    if (!Files.exists(root)) {
      return;
    }
    try (var stream = Files.walk(root)) {
      for (Path path : stream.sorted(Comparator.reverseOrder()).toList()) {
        Files.deleteIfExists(path);
      }
    }
  }
}
