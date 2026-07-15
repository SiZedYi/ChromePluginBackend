package com.bugblackbox.backend.service;

import java.security.SecureRandom;
import org.springframework.stereotype.Component;

@Component
public class ShareIdGenerator {
  private static final char[] ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz".toCharArray();
  private static final int SHARE_ID_LENGTH = 12;
  private final SecureRandom random = new SecureRandom();

  public String generate() {
    char[] value = new char[SHARE_ID_LENGTH];
    for (int i = 0; i < value.length; i += 1) {
      value[i] = ALPHABET[random.nextInt(ALPHABET.length)];
    }
    return new String(value);
  }
}
