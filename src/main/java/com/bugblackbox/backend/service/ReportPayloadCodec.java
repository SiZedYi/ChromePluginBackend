package com.bugblackbox.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipException;
import org.springframework.stereotype.Component;

@Component
public class ReportPayloadCodec {
  private static final int BUFFER_SIZE = 8192;
  private final ObjectMapper objectMapper;

  public ReportPayloadCodec(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  public byte[] decompress(byte[] compressed, long maxDecompressedBytes) {
    try (
        GZIPInputStream gzipInput = new GZIPInputStream(new ByteArrayInputStream(compressed));
        ByteArrayOutputStream output = new ByteArrayOutputStream()
    ) {
      byte[] buffer = new byte[BUFFER_SIZE];
      int read;
      while ((read = gzipInput.read(buffer)) != -1) {
        if (output.size() + read > maxDecompressedBytes) {
          throw ApiException.tooLarge("Decompressed report exceeds the configured size limit.");
        }
        output.write(buffer, 0, read);
      }
      return output.toByteArray();
    } catch (ZipException | EOFException exception) {
      throw ApiException.badRequest("Request body is not valid gzip.");
    } catch (IOException exception) {
      throw ApiException.badRequest("Request body could not be decompressed as gzip.");
    }
  }

  public JsonNode parseJson(byte[] jsonBytes) {
    try {
      JsonNode json = objectMapper.readTree(jsonBytes);
      if (json == null || !json.isObject()) {
        throw ApiException.badRequest("Report JSON root must be an object.");
      }
      return json;
    } catch (ApiException exception) {
      throw exception;
    } catch (IOException exception) {
      throw ApiException.badRequest("Request body is not valid JSON.");
    }
  }
}
