package com.lingying.digitalhuman.integration.http;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * 限制最大读取字节数，防止无 Content-Length 时内存被撑爆。
 */
public class LimitedInputStream extends FilterInputStream {

    private final long maxBytes;
    private long readBytes;

    public LimitedInputStream(InputStream in, long maxBytes) {
        super(in);
        if (maxBytes <= 0) {
            throw new IllegalArgumentException("maxBytes must be positive");
        }
        this.maxBytes = maxBytes;
    }

    @Override
    public int read() throws IOException {
        int value = super.read();
        if (value >= 0) {
            increment(1);
        }
        return value;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        int read = super.read(buffer, offset, length);
        if (read > 0) {
            increment(read);
        }
        return read;
    }

    private void increment(int count) throws IOException {
        readBytes += count;
        if (readBytes > maxBytes) {
            throw new IOException("exceeds max size");
        }
    }
}
