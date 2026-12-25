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
package com.alipay.sofa.rpc.codec.sofahessian.serialize;

import com.alipay.sofa.rpc.codec.sofahessian.HessianDecodeLimits;
import com.alipay.sofa.rpc.codec.sofahessian.SingleClassLoaderSofaSerializerFactory;
import com.alipay.sofa.rpc.core.exception.SofaRpcException;
import com.alipay.sofa.rpc.transport.ByteArrayWrapperByteBuf;
import com.caucho.hessian.io.HessianProtocolException;
import org.junit.Assert;
import org.junit.Test;

/**
 * Regression tests for hessian collection declared length validation (CVE-789 class).
 */
public class SofaRequestHessianSerializerCollectionLimitTest {

    /** 13-byte audit payload: fixed list type "[int" declaring 0x10000000 (268M) elements. */
    private static final String LONG_LIST_PAYLOAD_HEX = "567400045b696e746c10000000";

    @Test
    public void testDeclaredCollectionLengthExceedingBodyIsRejected() {
        SingleClassLoaderSofaSerializerFactory factory = new SingleClassLoaderSofaSerializerFactory();
        SofaRequestHessianSerializer serializer = new SofaRequestHessianSerializer(factory, factory);
        try {
            serializer.decodeObject(new ByteArrayWrapperByteBuf(hexToBytes(LONG_LIST_PAYLOAD_HEX)), null);
            Assert.fail("huge declared collection length must be rejected");
        } catch (SofaRpcException expected) {
            Throwable cause = expected;
            boolean found = false;
            while (cause != null) {
                if (cause.getMessage() != null && cause.getMessage().contains("exceeds maximum allowed")) {
                    found = true;
                    break;
                }
                cause = cause.getCause();
            }
            Assert.assertTrue("expected collection length guard error, got: " + expected, found);
        }
        // ThreadLocal bound must not leak after decode failure.
        try {
            HessianDecodeLimits.checkCollectionLength(100);
        } catch (HessianProtocolException e) {
            Assert.fail("decode limit context leaked: " + e.getMessage());
        }
    }

    @Test
    public void testMaxCollectionLengthGuard() throws Exception {
        HessianDecodeLimits.setMaxCollectionLength(16);
        try {
            HessianDecodeLimits.checkCollectionLength(16);
            try {
                HessianDecodeLimits.checkCollectionLength(17);
                Assert.fail("length above limit must be rejected");
            } catch (HessianProtocolException expected) {
                Assert.assertTrue(expected.getMessage().contains("exceeds maximum allowed 16"));
            }
            try {
                HessianDecodeLimits.checkCollectionLength(-1);
                Assert.fail("negative length must be rejected");
            } catch (HessianProtocolException expected) {
                Assert.assertTrue(expected.getMessage().contains("Illegal"));
            }
        } finally {
            HessianDecodeLimits.clear();
        }
    }

    private static byte[] hexToBytes(String hex) {
        byte[] result = new byte[hex.length() / 2];
        for (int i = 0; i < result.length; i++) {
            result[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return result;
    }
}
