package com.shatyuka.zhiliao.compat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.charset.StandardCharsets;

/** Bounded, byte-preserving transformation of JSON property names. */
public final class StreamTransforms {
    private StreamTransforms() {}

    public static final int MAX_REWRITE_BYTES = 4 * 1024 * 1024;

    private static byte[] replaceLiteral(byte[] input, String before, String after) {
        byte[] needle = before.getBytes(StandardCharsets.UTF_8);
        byte[] replacement = after.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream out = null;
        int last = 0;
        int i = 0;
        while (i <= input.length - needle.length) {
            boolean found = true;
            for (int j = 0; j < needle.length; j++) {
                if (input[i + j] != needle[j]) {
                    found = false;
                    break;
                }
            }
            if (found) {
                // A JSON property key must be followed by optional whitespace
                // and ':'. Do not modify an ordinary string value.
                int afterQuote = i + needle.length;
                while (afterQuote < input.length &&
                        (input[afterQuote] == ' ' || input[afterQuote] == '\n'
                         || input[afterQuote] == '\r' || input[afterQuote] == '\t'))
                    afterQuote++;
                found = afterQuote < input.length && input[afterQuote] == ':';
            }
            if (found) {
                if (out == null)
                    out = new ByteArrayOutputStream(input.length + 24);
                out.write(input, last, i - last);
                out.write(replacement, 0, replacement.length);
                i += needle.length;
                last = i;
            } else {
                i++;
            }
        }
        if (out == null)
            return input;
        out.write(input, last, input.length - last);
        return out.toByteArray();
    }

    /**
     * On EOF rewrites only exact property names, preserving every other byte.
     * If the stream exceeds the budget, the entire prefix is replayed and the
     * remainder left untouched: no truncation and no unbounded allocation.
     * The source stream is not closed here; its owner retains that responsibility.
     */
    public static InputStream hideSearchWords(InputStream source, int maxBytes) {
        if (source == null)
            return null;
        if (maxBytes <= 0)
            throw new IllegalArgumentException("maxBytes must be positive");

        ByteArrayOutputStream prefix = new ByteArrayOutputStream(
                Math.min(maxBytes, 8192));
        byte[] buffer = new byte[8192];
        try {
            int bytesRead;
            while ((bytesRead = source.read(buffer)) != -1) {
                if (bytesRead == 0) {
                    int single = source.read();
                    if (single < 0)
                        break;
                    prefix.write(single);
                } else {
                    prefix.write(buffer, 0, bytesRead);
                }
                if (prefix.size() > maxBytes)
                    return new SequenceInputStream(
                            new ByteArrayInputStream(prefix.toByteArray()), source);
            }
        } catch (IOException readFailure) {
            // Preserve the prefix even if the underlying source cannot continue.
            return new SequenceInputStream(
                    new ByteArrayInputStream(prefix.toByteArray()), source);
        }
        byte[] original = prefix.toByteArray();
        byte[] changed = replaceLiteral(original,
                "\"searchWords\"", "\"searchWords_bak\"");
        changed = replaceLiteral(changed,
                "\"search_words\"", "\"search_words_bak\"");
        return new ByteArrayInputStream(changed);
    }
}
