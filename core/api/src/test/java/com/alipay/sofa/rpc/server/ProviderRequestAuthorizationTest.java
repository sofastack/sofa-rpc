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
package com.alipay.sofa.rpc.server;

import com.alipay.sofa.rpc.config.ProviderConfig;
import com.alipay.sofa.rpc.core.exception.SofaRpcRuntimeException;
import com.alipay.sofa.rpc.core.request.SofaRequest;
import org.junit.Assert;
import org.junit.Test;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Security regression tests for provider request authorization and credential
 * exposure boundaries.
 */
public class ProviderRequestAuthorizationTest {

    public interface DemoService {
        String hello();
    }

    public static class DemoServiceImpl implements DemoService {
        @Override
        public String hello() {
            return "hello";
        }

        public String getAppConfig() {
            return "secret";
        }
    }

    private ProviderConfig<Object> newConfig(String interfaceId) {
        ProviderConfig<Object> config = new ProviderConfig<Object>();
        config.setInterfaceId(interfaceId);
        return config;
    }

    @Test
    public void testInterfaceIdMustBeInterface() {
        ProviderConfig<Object> config = newConfig(DemoServiceImpl.class.getName());
        try {
            config.getProxyClass();
            Assert.fail("implementation class as interfaceId must be rejected");
        } catch (SofaRpcRuntimeException expected) {
            Assert.assertTrue(expected.getMessage().contains("interface class"));
        }
    }

    @Test
    public void testImplementationInternalMethodRejected() throws Exception {
        ProviderConfig<Object> config = newConfig(DemoService.class.getName());
        SofaRequest request = new SofaRequest();
        request.setMethodName("getAppConfig");
        request.setMethod(DemoServiceImpl.class.getMethod("getAppConfig"));
        Assert.assertFalse(ProviderProxyInvoker.isMethodAllowed(config, request));
    }

    @Test
    public void testObjectMethodRejected() throws Exception {
        ProviderConfig<Object> config = newConfig(DemoService.class.getName());
        SofaRequest request = new SofaRequest();
        request.setMethodName("toString");
        request.setMethod(Object.class.getMethod("toString"));
        Assert.assertFalse(ProviderProxyInvoker.isMethodAllowed(config, request));
    }

    @Test
    public void testMethodsLimitEnforced() throws Exception {
        ProviderConfig<Object> config = newConfig(DemoService.class.getName());
        ConcurrentMap<String, Boolean> methods = new ConcurrentHashMap<String, Boolean>();
        methods.put("hello", Boolean.TRUE);
        methods.put("getAppConfig", Boolean.FALSE);
        config.setMethodsLimit(methods);

        SofaRequest allowed = new SofaRequest();
        allowed.setMethodName("hello");
        allowed.setMethod(DemoService.class.getMethod("hello"));
        Assert.assertTrue(ProviderProxyInvoker.isMethodAllowed(config, allowed));

        SofaRequest denied = new SofaRequest();
        denied.setMethodName("getAppConfig");
        denied.setMethod(DemoServiceImpl.class.getMethod("getAppConfig"));
        Assert.assertFalse(ProviderProxyInvoker.isMethodAllowed(config, denied));

        SofaRequest notExported = new SofaRequest();
        notExported.setMethodName("notExported");
        notExported.setMethod(DemoService.class.getMethod("hello"));
        Assert.assertFalse(ProviderProxyInvoker.isMethodAllowed(config, notExported));
    }

    @Test
    public void testInterfaceMethodAllowedWithoutBootstrapLimit() throws Exception {
        ProviderConfig<Object> config = newConfig(DemoService.class.getName());
        SofaRequest request = new SofaRequest();
        request.setMethodName("hello");
        request.setMethod(DemoService.class.getMethod("hello"));
        Assert.assertTrue(ProviderProxyInvoker.isMethodAllowed(config, request));
    }
}
