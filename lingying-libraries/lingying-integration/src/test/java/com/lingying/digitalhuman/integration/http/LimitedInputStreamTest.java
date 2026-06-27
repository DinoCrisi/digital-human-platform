package com.lingying.digitalhuman.integration.http;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LimitedInputStreamTest {

    @Test
    void read_shouldRespectMaxBytes() throws IOException {
        byte[] data = new byte[] {1, 2, 3, 4};
        try (LimitedInputStream in = new LimitedInputStream(new ByteArrayInputStream(data), 4)) {
            assertEquals(4, in.readAllBytes().length);
        }
    }

    @Test
    void read_shouldThrowWhenExceedingMaxBytes() throws IOException {
        byte[] data = new byte[] {1, 2, 3, 4, 5};
        LimitedInputStream in = new LimitedInputStream(new ByteArrayInputStream(data), 4);
        assertThrows(IOException.class, () -> in.readAllBytes());
        in.close();
    }
}
