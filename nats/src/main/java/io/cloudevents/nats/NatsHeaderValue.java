/*
 * Copyright 2018-Present The CloudEvents Authors
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p>
 * http://www.apache.org/licenses/LICENSE-2.0
 * <p>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package io.cloudevents.nats;

import io.cloudevents.rw.CloudEventRWException;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

/** CloudEvents NATS binding section 3.1.3.2. A literal '+' is not a space. */
final class NatsHeaderValue {
    private static final HexFormat HEX = HexFormat.of().withUpperCase();

    private NatsHeaderValue() {
    }

    static String encode(String name, String value) {
        for (int i = 0; i < value.length(); i++) {
            if (needsEncoding(value.charAt(i))) {
                return encodeUtf8(name, value);
            }
        }
        return value;
    }

    private static boolean needsEncoding(int c) {
        return c < '!' || c > '~' || c == '"' || c == '%';
    }

    private static String encodeUtf8(String name, String value) {
        try {
            ByteBuffer bytes = StandardCharsets.UTF_8.newEncoder().encode(CharBuffer.wrap(value));
            StringBuilder result = new StringBuilder(bytes.remaining());
            while (bytes.hasRemaining()) {
                byte b = bytes.get();
                if (!needsEncoding(b)) {
                    result.append((char) b);
                } else {
                    HEX.toHexDigits(result.append('%'), b);
                }
            }
            return result.toString();
        } catch (CharacterCodingException e) {
            throw CloudEventRWException.newInvalidAttributeValue(name, value, e);
        }
    }

    static String decode(String name, String value) {
        try {
            String unquoted = unquote(value.trim());
            if (unquoted.indexOf('%') == -1) {
                return unquoted;
            }
            ByteBuffer bytes = ByteBuffer.allocate(unquoted.length());
            for (int i = 0; i < unquoted.length(); i++) {
                char c = unquoted.charAt(i);
                if (c == '%') {
                    if (i + 2 >= unquoted.length()) {
                        throw new IllegalArgumentException("Incomplete percent escape");
                    }
                    bytes.put((byte) HexFormat.fromHexDigits(unquoted, i + 1, i + 3));
                    i += 2;
                } else {
                    bytes.put((byte) c);
                }
            }
            return StandardCharsets.UTF_8.newDecoder().decode(bytes.flip()).toString();
        } catch (IllegalArgumentException | CharacterCodingException e) {
            throw CloudEventRWException.newInvalidAttributeValue(name, value, e);
        }
    }

    // Legacy quoted strings must be unescaped before the single percent-decoding pass.
    private static String unquote(String value) {
        if (value.indexOf('"') == -1) {
            return value;
        }
        StringBuilder result = new StringBuilder(value.length());
        boolean quoted = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '"') {
                quoted = !quoted;
            } else if (quoted && c == '\\' && i + 1 < value.length()) {
                result.append(value.charAt(++i));
            } else {
                result.append(c);
            }
        }
        if (quoted) {
            throw new IllegalArgumentException("Unterminated quoted string");
        }
        return result.toString();
    }
}
