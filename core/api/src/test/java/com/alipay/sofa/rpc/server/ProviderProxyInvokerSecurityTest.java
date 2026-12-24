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
import org.junit.Assert;
import org.junit.Test;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Security regression tests for provider interfaceId validation and method limits.
 */
public class ProviderProxyInvokerSecurityTest {

    public interface DemoService {
        String hello();
    }

    public static class DemoServiceImpl implements DemoService {
        @Override
        public String hello() {
            return "hello";
        }
    }

    @Test
    public void testInterfaceIdMustBeInterface() {
        ProviderConfig<Object> config = new ProviderConfig<Object>();
        config.setInterfaceId(DemoServiceImpl.class.getName());
        try {
            config.getProxyClass();
            Assert.fail("implementation class as interfaceId must be rejected");
        } catch (SofaRpcRuntimeException expected) {
            Assert.assertTrue(expected.getMessage().contains("interface class"));
        }
    }

    @Test
    public void testInterfaceIdInterfaceAccepted() {
        ProviderConfig<DemoService> config = new ProviderConfig<DemoService>();
        config.setInterfaceId(DemoService.class.getName());
        Assert.assertEquals(DemoService.class, config.getProxyClass());
    }

    @Test
    public void testMethodsLimitEnforced() {
        ProviderConfig<Object> config = new ProviderConfig<Object>();
        ConcurrentMap<String, Boolean> methods = new ConcurrentHashMap<String, Boolean>();
        methods.put("hello", Boolean.TRUE);
        methods.put("getRuntimeEnv", Boolean.FALSE);
        config.setMethodsLimit(methods);
        Assert.assertTrue(ProviderProxyInvoker.isMethodAllowed(config, "hello"));
        Assert.assertFalse(ProviderProxyInvoker.isMethodAllowed(config, "getRuntimeEnv"));
        Assert.assertFalse(ProviderProxyInvoker.isMethodAllowed(config, "notExported"));
        Assert.assertTrue(ProviderProxyInvoker.isMethodAllowed(new ProviderConfig<Object>(), "hello"));
    }
}
