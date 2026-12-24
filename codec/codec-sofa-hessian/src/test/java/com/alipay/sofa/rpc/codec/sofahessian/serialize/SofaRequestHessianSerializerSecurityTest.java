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

import com.alipay.hessian.ClassNameResolver;
import com.alipay.hessian.NameBlackListFilter;
import com.alipay.sofa.rpc.codec.sofahessian.SingleClassLoaderSofaSerializerFactory;
import com.alipay.sofa.rpc.core.exception.SofaRpcException;
import com.alipay.sofa.rpc.core.request.SofaRequest;
import com.alipay.sofa.rpc.transport.AbstractByteBuf;
import com.alipay.sofa.rpc.transport.ByteArrayWrapperByteBuf;
import com.caucho.hessian.io.SerializerFactory;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.util.Collections;

/**
 * Security regression tests for SofaRequestHessianSerializer.
 */
public class SofaRequestHessianSerializerSecurityTest {

    /** Hessian stream: object of type poc.CanaryFree with field marker="unset". */
    private static final String CANARY_PAYLOAD_HEX = "4f9e706f632e43616e6172794672656591066d61726b65726f9005756e736574";

    @Before
    public void clearCanaryState() {
        System.clearProperty("sofa.rpc.test.canary.static");
        System.clearProperty("sofa.rpc.test.canary.ctor");
    }

    @Test
    public void testArbitraryRootTypeIsNotInstantiated() {
        SerializerFactory factory = new SingleClassLoaderSofaSerializerFactory();
        SofaRequestHessianSerializer serializer = new SofaRequestHessianSerializer(factory, factory);
        try {
            serializer.decodeObject(new ByteArrayWrapperByteBuf(hexToBytes(CANARY_PAYLOAD_HEX)), null);
            Assert.fail("payload with arbitrary root type must be rejected");
        } catch (SofaRpcException expected) {
            // expected: root object is decoded as SofaRequest, no CanaryFree instance is created
        }
        Assert.assertNull("canary class must not be initialized",
            System.getProperty("sofa.rpc.test.canary.static"));
        Assert.assertNull("canary constructor must not run",
            System.getProperty("sofa.rpc.test.canary.ctor"));
    }

    @Test
    public void testBlacklistedTypeIsRejectedBeforeClassLoading() {
        SingleClassLoaderSofaSerializerFactory factory = new SingleClassLoaderSofaSerializerFactory();
        ClassNameResolver resolver = new ClassNameResolver();
        resolver.addFilter(new NameBlackListFilter(Collections.singletonList("poc."), 8192));
        factory.setClassNameResolver(resolver);
        SofaRequestHessianSerializer serializer = new SofaRequestHessianSerializer(factory, factory);
        try {
            serializer.decodeObject(new ByteArrayWrapperByteBuf(hexToBytes(CANARY_PAYLOAD_HEX)), null);
            Assert.fail("blacklisted type must be rejected");
        } catch (SofaRpcException expected) {
            // expected: rejected before Class.forName triggers static initialization
        }
        Assert.assertNull("blacklisted class must not be initialized",
            System.getProperty("sofa.rpc.test.canary.static"));
        Assert.assertNull("blacklisted class constructor must not run",
            System.getProperty("sofa.rpc.test.canary.ctor"));
    }

    @Test
    public void testValidSofaRequestRoundTrip() {
        SingleClassLoaderSofaSerializerFactory factory = new SingleClassLoaderSofaSerializerFactory();
        SofaRequestHessianSerializer serializer = new SofaRequestHessianSerializer(factory, factory);
        SofaRequest request = new SofaRequest();
        request.setTargetServiceUniqueName("com.alipay.sofa.rpc.test.HelloService:1.0");
        request.setMethodName("sayHello");
        request.setMethodArgSigs(new String[0]);
        request.setMethodArgs(new Object[0]);

        AbstractByteBuf encoded = serializer.encodeObject(request, null);
        SofaRequest decoded = serializer.decodeObject(encoded, null);
        Assert.assertEquals("com.alipay.sofa.rpc.test.HelloService:1.0", decoded.getTargetServiceUniqueName());
        Assert.assertEquals("sayHello", decoded.getMethodName());
        Assert.assertEquals("com.alipay.sofa.rpc.test.HelloService", decoded.getInterfaceName());
    }

    private static byte[] hexToBytes(String hex) {
        Assert.assertEquals(0, hex.length() % 2);
        byte[] result = new byte[hex.length() / 2];
        for (int i = 0; i < result.length; i++) {
            result[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return result;
    }
}
