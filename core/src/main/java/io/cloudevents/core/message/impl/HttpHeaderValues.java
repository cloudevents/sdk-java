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

package io.cloudevents.core.message.impl;

import io.cloudevents.core.v1.CloudEventV1;
import io.cloudevents.rw.CloudEventRWException;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/**
 * Encodes and decodes the values of CloudEvents HTTP headers in binary mode, as described in section 3.1.3.2
 * "HTTP Header Values" of the HTTP protocol binding.
 * <p>
 * Setting the system property {@code io.cloudevents.http.percentEncoding} to {@code false} turns this off, so the
 * values are written and read as they are, like the earlier versions of the SDK did. The property is read once.
 */
public final class HttpHeaderValues {

    static final String PERCENT_ENCODING_PROPERTY = "io.cloudevents.http.percentEncoding";

    // Not final so that the tests can change it
    static volatile boolean percentEncoding = percentEncodingProperty();

    private static final char[] UPPER_HEX = "0123456789ABCDEF".toCharArray();

    private HttpHeaderValues() {
    }

    /**
     * Percent-encode an attribute value for its HTTP header. The bytes of its UTF-8 form outside U+0021-U+007E are
     * encoded, along with {@code %} and {@code "}. A space is only encoded when it is leading or trailing. The value
     * of {@code datacontenttype} is returned as is, since it goes to the Content-Type header.
     *
     * @param name  the attribute name
     * @param value the attribute value
     * @return the header value
     * @throws CloudEventRWException if the value can't be encoded as UTF-8
     */
    public static String encode(String name, String value) throws CloudEventRWException {
        if (value == null || !percentEncoding || CloudEventV1.DATACONTENTTYPE.equals(name) || !needsEncoding(value)) {
            return value;
        }
        byte[] bytes;
        try {
            ByteBuffer buffer = StandardCharsets.UTF_8.newEncoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .encode(CharBuffer.wrap(value));
            bytes = new byte[buffer.remaining()];
            buffer.get(bytes);
        } catch (CharacterCodingException e) {
            throw CloudEventRWException.newInvalidAttributeValue(name, value, e);
        }
        int first = 0;
        int last = bytes.length;
        while (first < last && bytes[first] == ' ') {
            first++;
        }
        while (last > first && bytes[last - 1] == ' ') {
            last--;
        }
        StringBuilder builder = new StringBuilder(bytes.length);
        for (int i = 0; i < bytes.length; i++) {
            int b = bytes[i] & 0xFF;
            if ((b == ' ' && i >= first && i < last) || (b > 0x20 && b < 0x7F && b != '%' && b != '"')) {
                builder.append((char) b);
            } else {
                builder.append('%').append(UPPER_HEX[b >> 4]).append(UPPER_HEX[b & 0xF]);
            }
        }
        return builder.toString();
    }

    /**
     * Decode an HTTP header value to an attribute value. Leading and trailing spaces and tabs are removed, double
     * quotes that aren't percent-encoded are removed, a backslash within double quotes escapes the next character
     * and percent-encoded bytes are decoded. A {@code %} that isn't followed by two hex digits is kept as is.
     *
     * @param name  the attribute or header name, used in the exception
     * @param value the header value
     * @return the attribute value
     * @throws CloudEventRWException if the decoded bytes are not valid UTF-8
     */
    public static String decode(String name, String value) throws CloudEventRWException {
        if (value == null || !percentEncoding) {
            return value;
        }
        int start = 0;
        int end = value.length();
        while (start < end && isSpaceOrTab(value.charAt(start))) {
            start++;
        }
        while (end > start && isSpaceOrTab(value.charAt(end - 1))) {
            end--;
        }
        String trimmed = value.substring(start, end);
        if (trimmed.indexOf('%') < 0 && trimmed.indexOf('"') < 0) {
            return trimmed;
        }

        // The quotes and the backslash escapes within them are processed before the percent-decoding
        StringBuilder unquoted = new StringBuilder(trimmed.length());
        boolean inQuote = false;
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c == '"') {
                inQuote = !inQuote;
            } else if (c == '\\' && inQuote && i + 1 < trimmed.length()) {
                unquoted.append(trimmed.charAt(++i));
            } else {
                unquoted.append(c);
            }
        }

        ByteArrayOutputStream bytes = new ByteArrayOutputStream(unquoted.length());
        int i = 0;
        while (i < unquoted.length()) {
            char c = unquoted.charAt(i);
            if (c == '%' && i + 2 < unquoted.length()
                && hexValue(unquoted.charAt(i + 1)) >= 0 && hexValue(unquoted.charAt(i + 2)) >= 0) {
                bytes.write(hexValue(unquoted.charAt(i + 1)) << 4 | hexValue(unquoted.charAt(i + 2)));
                i += 3;
            } else if (c < 0x80) {
                bytes.write(c);
                i++;
            } else {
                int codePoint = Character.codePointAt(unquoted, i);
                bytes.writeBytes(new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8));
                i += Character.charCount(codePoint);
            }
        }

        try {
            return StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes.toByteArray()))
                .toString();
        } catch (CharacterCodingException e) {
            throw CloudEventRWException.newInvalidAttributeValue(name, value, e);
        }
    }

    static boolean percentEncodingProperty() {
        String value = System.getProperty(PERCENT_ENCODING_PROPERTY);
        return value == null || !"false".equalsIgnoreCase(value.trim());
    }

    private static boolean needsEncoding(String value) {
        int last = value.length() - 1;
        for (int i = 0; i <= last; i++) {
            char c = value.charAt(i);
            if (c == ' ' ? (i == 0 || i == last) : (c < 0x21 || c > 0x7E || c == '%' || c == '"')) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSpaceOrTab(char c) {
        return c == ' ' || c == '\t';
    }

    private static int hexValue(char c) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        }
        if (c >= 'a' && c <= 'f') {
            return c - 'a' + 10;
        }
        if (c >= 'A' && c <= 'F') {
            return c - 'A' + 10;
        }
        return -1;
    }
}
