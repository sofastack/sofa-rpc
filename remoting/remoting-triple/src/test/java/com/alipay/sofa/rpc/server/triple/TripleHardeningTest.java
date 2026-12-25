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

import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPOutputStream;

/**
 * Regression tests for bounded gzip decompression and worker-thread isolation.
 */
public class TripleHardeningTest {

    @Test
    public void testGzipBombIsRejectedByRatioLimit() throws Exception {
        byte[] plain = new byte[16 * 1024 * 1024];
        byte[] compressed = gzip(plain);
        Assert.assertTrue("compressed bomb should be small", compressed.length < 64 * 1024);
        InputStream in = new BoundedGzipDecompressor(8 * 1024 * 1024, 64)
            .decompress(new ByteArrayInputStream(compressed));
        byte[] buf = new byte[8192];
        long total = 0;
        try {
            int n;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > 16 * 1024 * 1024) {
                    Assert.fail("decompression was not bounded");
                }
            }
            Assert.fail("gzip bomb must be rejected");
        } catch (IOException expected) {
            Assert.assertTrue(expected.getMessage().contains("exceeds limit"));
        }
        Assert.assertTrue("must abort well before decompressing the full bomb, read=" + total,
            total < 2 * 1024 * 1024);
    }

    @Test
    public void testNormalGzipMessageDecompresses() throws Exception {
        byte[] plain = "hello-sofa-rpc-gzip".getBytes("UTF-8");
        byte[] compressed = gzip(plain);
        InputStream in = new BoundedGzipDecompressor(8 * 1024 * 1024, 64)
            .decompress(new ByteArrayInputStream(compressed));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[64];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        Assert.assertArrayEquals(plain, out.toByteArray());
    }

    @Test
    public void testExecutorSurvivesError() throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            ExceptionCatchingExecutor executor = new ExceptionCatchingExecutor(pool);
            executor.execute(new Runnable() {
                @Override
                public void run() {
                    throw new OutOfMemoryError("simulated");
                }
            });
            final CountDownLatch latch = new CountDownLatch(1);
            final AtomicBoolean ran = new AtomicBoolean(false);
            executor.execute(new Runnable() {
                @Override
                public void run() {
                    ran.set(true);
                    latch.countDown();
                }
            });
            Assert.assertTrue("worker thread must survive Error", latch.await(5, TimeUnit.SECONDS));
            Assert.assertTrue(ran.get());
        } finally {
            pool.shutdownNow();
        }
    }

    private static byte[] gzip(byte[] data) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        GZIPOutputStream gzip = new GZIPOutputStream(out);
        gzip.write(data);
        gzip.close();
        return out.toByteArray();
    }
}
