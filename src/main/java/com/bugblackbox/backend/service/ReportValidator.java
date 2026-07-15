package com.bugblackbox.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class ReportValidator {
  private static final Set<String> MODES = Set.of("activeTab", "allTabs");

  public ValidReport validate(JsonNode report) {
    requireObject(report, "report");
    validateVersion(report.path("version"));
    requireTextMode(report.path("mode"));
    requireNumber(report.path("rootTabId"), "rootTabId");
    requireNumber(report.path("startedAt"), "startedAt");
    requireNumber(report.path("stoppedAt"), "stoppedAt");
    requireNumber(report.path("durationSeconds"), "durationSeconds");
    requireArray(report.path("events"), "events");
    requireArray(report.path("tabs"), "tabs");
    requireArray(report.path("screenshots"), "screenshots");
    requireArray(report.path("replayTabs"), "replayTabs");
    requireObject(report.path("summary"), "summary");

    validateEvents(report.path("events"), "events");
    validateTabs(report.path("tabs"));
    validateScreenshots(report.path("screenshots"));

    return new ValidReport("3", deriveRootUrl(report));
  }

  private void validateVersion(JsonNode version) {
    if (version.isNumber() && version.asText().equals("3")) {
      return;
    }
    if (version.isTextual() && version.asText().equals("3")) {
      return;
    }
    throw ApiException.badRequest("version must be 3.");
  }

  private void requireTextMode(JsonNode mode) {
    if (!mode.isTextual() || !MODES.contains(mode.asText())) {
      throw ApiException.badRequest("mode must be activeTab or allTabs.");
    }
  }

  private void validateTabs(JsonNode tabs) {
    for (int i = 0; i < tabs.size(); i += 1) {
      JsonNode tab = tabs.get(i);
      requireObject(tab, "tabs[" + i + "]");
      requireNumber(tab.path("tabId"), "tabs[" + i + "].tabId");
      if (tab.has("url") && !tab.path("url").isTextual()) {
        throw ApiException.badRequest("tabs[" + i + "].url must be a string.");
      }
      if (tab.has("events")) {
        requireArray(tab.path("events"), "tabs[" + i + "].events");
        validateEvents(tab.path("events"), "tabs[" + i + "].events");
      }
      if (tab.has("screenshot") && !tab.path("screenshot").isNull()) {
        requireObject(tab.path("screenshot"), "tabs[" + i + "].screenshot");
        validateScreenshotDataUrl(tab.path("screenshot").path("dataUrl"), "tabs[" + i + "].screenshot.dataUrl");
      }
      if (tab.has("screenshotBase64") && !tab.path("screenshotBase64").isNull() && !tab.path("screenshotBase64").isTextual()) {
        throw ApiException.badRequest("tabs[" + i + "].screenshotBase64 must be a string or null.");
      }
    }
  }

  private void validateEvents(JsonNode events, String path) {
    for (int i = 0; i < events.size(); i += 1) {
      JsonNode event = events.get(i);
      requireObject(event, path + "[" + i + "]");
      if (!event.path("type").isTextual()) {
        throw ApiException.badRequest(path + "[" + i + "].type must be a string.");
      }
      requireNumber(event.path("tabId"), path + "[" + i + "].tabId");
      requireNumber(event.path("timestamp"), path + "[" + i + "].timestamp");
      requireNumber(event.path("relativeTime"), path + "[" + i + "].relativeTime");
    }
  }

  private void validateScreenshots(JsonNode screenshots) {
    for (int i = 0; i < screenshots.size(); i += 1) {
      JsonNode screenshot = screenshots.get(i);
      requireObject(screenshot, "screenshots[" + i + "]");
      validateScreenshotDataUrl(screenshot.path("dataUrl"), "screenshots[" + i + "].dataUrl");
    }
  }

  private void validateScreenshotDataUrl(JsonNode dataUrl, String path) {
    if (!dataUrl.isTextual()) {
      throw ApiException.badRequest(path + " must be a string.");
    }
  }

  private String deriveRootUrl(JsonNode report) {
    long rootTabId = report.path("rootTabId").asLong();
    JsonNode tabs = report.path("tabs");
    for (JsonNode tab : tabs) {
      if (tab.path("tabId").isNumber() && tab.path("tabId").asLong() == rootTabId && tab.path("url").isTextual()) {
        return tab.path("url").asText();
      }
    }
    if (tabs.size() > 0 && tabs.get(0).path("url").isTextual()) {
      return tabs.get(0).path("url").asText();
    }
    if (report.path("tabUrl").isTextual()) {
      return report.path("tabUrl").asText();
    }
    return "";
  }

  private void requireObject(JsonNode node, String path) {
    if (!node.isObject()) {
      throw ApiException.badRequest(path + " must be an object.");
    }
  }

  private void requireArray(JsonNode node, String path) {
    if (!node.isArray()) {
      throw ApiException.badRequest(path + " must be an array.");
    }
  }

  private void requireNumber(JsonNode node, String path) {
    if (!node.isNumber()) {
      throw ApiException.badRequest(path + " must be a number.");
    }
  }

  public record ValidReport(String version, String rootUrl) {
  }
}
