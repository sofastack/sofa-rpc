/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.alipay.sofa.rpc.server.triple;

import com.alipay.sofa.rpc.common.RpcConfigs;
import com.alipay.sofa.rpc.common.RpcOptions;
import io.grpc.Decompressor;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

/**
 * gzip decompressor that bounds both the compression ratio and the absolute
 * decompressed size, preventing gzip bombs from allocating unbounded heap.
 */
public class BoundedGzipDecompressor implements Decompressor {

    public static final String GZIP_ENCODING          = "gzip";
    private static final int   DEFAULT_MAX_RATIO      = 64;
    private static final int   MIN_DECOMPRESSED_FLOOR = 1024 * 1024;
    private static final int   DEFAULT_PAYLOAD_MAX    = 8 * 1024 * 1024;
    private static final int   BUFFER_SIZE            = 8192;

    private final int          maxDecompressedBytes;
    private final int          maxCompressionRatio;

    public BoundedGzipDecompressor() {
        this(defaultPayloadMax(), DEFAULT_MAX_RATIO);
    }

    public BoundedGzipDecompressor(int maxDecompressedBytes, int maxCompressionRatio) {
        this.maxDecompressedBytes = maxDecompressedBytes > 0 ? maxDecompressedBytes : DEFAULT_PAYLOAD_MAX;
        this.maxCompressionRatio = maxCompressionRatio > 0 ? maxCompressionRatio : DEFAULT_MAX_RATIO;
    }

    private static int defaultPayloadMax() {
        int value = RpcConfigs.getIntValue(RpcOptions.TRANSPORT_PAYLOAD_MAX);
        return value > 0 ? value : DEFAULT_PAYLOAD_MAX;
    }

    @Override
    public String getMessageEncoding() {
        return GZIP_ENCODING;
    }

    @Override
    public InputStream decompress(InputStream is) throws IOException {
        final byte[] compressed = readCompressed(is);
        long ratioLimit = (long) compressed.length * maxCompressionRatio;
        long limit = Math.max(MIN_DECOMPRESSED_FLOOR, ratioLimit);
        if (limit > maxDecompressedBytes) {
            limit = maxDecompressedBytes;
        }
        final long finalLimit = limit;
        final GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(compressed));
        return new InputStream() {
            private long count;

            @Override
            public int read() throws IOException {
                int b = gzip.read();
                if (b >= 0) {
                    count++;
                    checkLimit();
                }
                return b;
            }

            @Override
            public int read(byte[] b, int off, int len) throws IOException {
                int n = gzip.read(b, off, len);
                if (n > 0) {
                    count += n;
                    checkLimit();
                }
                return n;
            }

            private void checkLimit() throws IOException {
                if (count > finalLimit) {
                    throw new IOException("gzip decompressed size exceeds limit " + finalLimit
                        + " (compressed=" + compressed.length + ", ratioLimit=" + maxCompressionRatio + ")");
                }
            }

            @Override
            public void close() throws IOException {
                gzip.close();
            }
        };
    }

    private byte[] readCompressed(InputStream is) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[BUFFER_SIZE];
        int total = 0;
        int n;
        while ((n = is.read(buffer)) != -1) {
            total += n;
            if (total > maxDecompressedBytes) {
                throw new IOException("compressed gzip message exceeds limit " + maxDecompressedBytes);
            }
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }
}
