package com.shatyuka.zhiliao.compat;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;

import static org.junit.Assert.*;

public class StreamTransformsTest {
    private static byte[] utf8(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] all(InputStream stream) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] bytes = new byte[109];
        int read;
        while ((read = stream.read(bytes)) != -1)
            out.write(bytes, 0, read);
        return out.toByteArray();
    }

    private static String transform(String input, int budget) throws IOException {
        return new String(all(StreamTransforms.hideSearchWords(
                new ByteArrayInputStream(utf8(input)), budget)), StandardCharsets.UTF_8);
    }

    @Test
    public void replacesOnlyPropertyKeysNotStringValues() throws Exception {
        String input = "{\"searchWords\":1,\"search_words\" :true,"
                + "\"title\":\"searchWords\",\"value\":\"search_words\"}";
        String expected = "{\"searchWords_bak\":1,\"search_words_bak\" :true,"
                + "\"title\":\"searchWords\",\"value\":\"search_words\"}";
        assertEquals(expected, transform(input, 1024));
    }

    @Test
    public void transformationIsIdempotent() throws Exception {
        Random r = new Random(0x1218);
        String[] keys = {"searchWords", "search_words", "title", "answer", "searchWords_bak"};
        for (int t = 0; t < 1500; t++) {
            StringBuilder input = new StringBuilder("{");
            int count = r.nextInt(15) + 1;
            for (int i = 0; i < count; i++) {
                if (i != 0)
                    input.append(',');
                input.append('"').append(keys[r.nextInt(keys.length)])
                        .append("\":\"searchWords\"");
            }
            input.append('}');
            String once = transform(input.toString(), 4096);
            assertEquals(once, transform(once, 4096));
        }
    }

    @Test
    public void overflowReplaysAllBytesWithoutAnyTransformation() throws Exception {
        String value = "{\"searchWords\":123,\"data\":\""
                + new String(new char[500]).replace('\0', 'x') + "\"}";
        byte[] input = utf8(value);
        byte[] output = all(StreamTransforms.hideSearchWords(
                new ByteArrayInputStream(input), 37));
        assertArrayEquals(input, output);
    }

    @Test
    public void arbitraryBinaryInputIsNotAlteredWhenNoKeyOccurs() throws Exception {
        Random r = new Random(0xB17E);
        for (int i = 0; i < 1000; i++) {
            byte[] bytes = new byte[r.nextInt(128)];
            r.nextBytes(bytes);
            assertArrayEquals(bytes, all(StreamTransforms.hideSearchWords(
                    new ByteArrayInputStream(bytes), 512)));
        }
    }

    @Test
    public void nullAndBudgetContractsAreEnforced() {
        assertNull(StreamTransforms.hideSearchWords(null, 20));
        try {
            StreamTransforms.hideSearchWords(new ByteArrayInputStream(new byte[0]), 0);
            fail("invalid budget accepted");
        } catch (IllegalArgumentException expected) {
        }
    }

    @Test
    public void manyShortReadsDoNotTruncateOrDuplicateContent() throws Exception {
        byte[] original = utf8("{\"searchWords\" : \"ok\",\"search_words\":false}");
        InputStream chunks = new ByteArrayInputStream(original) {
            @Override
            public synchronized int read(byte[] bytes, int off, int length) {
                return super.read(bytes, off, Math.min(length, 1));
            }
        };
        byte[] output = all(StreamTransforms.hideSearchWords(chunks, 1024));
        assertEquals("{\"searchWords_bak\" : \"ok\",\"search_words_bak\":false}",
                new String(output, StandardCharsets.UTF_8));
    }
}
