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

import com.alipay.sofa.rpc.common.RpcConstants;
import com.alipay.sofa.rpc.config.ProviderConfig;
import com.alipay.sofa.rpc.context.RpcInvokeContext;
import com.alipay.sofa.rpc.core.exception.RpcErrorType;
import com.alipay.sofa.rpc.core.exception.SofaRpcException;
import com.alipay.sofa.rpc.core.request.SofaRequest;
import com.alipay.sofa.rpc.core.response.SofaResponse;
import com.alipay.sofa.rpc.filter.FilterChain;
import com.alipay.sofa.rpc.filter.ProviderInvoker;
import com.alipay.sofa.rpc.invoke.Invoker;

import java.lang.reflect.Method;
import java.util.Map;

/**
 * 服务端调用链入口
 *
 * @author <a href=mailto:zhanggeng.zg@antfin.com>GengZhang</a>
 */
public class ProviderProxyInvoker implements Invoker {

    /**
     * 对应的客户端信息
     */
    private final ProviderConfig providerConfig;

    /**
     * 过滤器执行链
     */
    private final FilterChain    filterChain;

    /**
     * 构造执行链
     *
     * @param providerConfig 服务端配置
     */
    public ProviderProxyInvoker(ProviderConfig providerConfig) {
        this.providerConfig = providerConfig;
        // 最底层是调用过滤器
        this.filterChain = FilterChain.buildProviderChain(providerConfig,
            new ProviderInvoker(providerConfig));
    }

    /**
     * proxy拦截的调用
     *
     * @param request 请求消息
     * @return 调用结果
     * @throws SofaRpcException rpc异常
     */
    @Override
    public SofaResponse invoke(SofaRequest request) throws SofaRpcException {
        if (!isMethodAllowed(providerConfig, request)) {
            String methodName = request == null ? null : request.getMethodName();
            throw new SofaRpcException(RpcErrorType.SERVER_NOT_FOUND_INVOKER,
                "Method [" + methodName + "] is not allowed to invoke on service ["
                    + (providerConfig != null ? providerConfig.getInterfaceId() : null) + "]");
        }
        RpcInvokeContext.getContext().put(RpcConstants.INTERNAL_KEY_PROVIDER_FILTER_START_TIME_NANO, System.nanoTime());
        SofaResponse sofaResponse = filterChain.invoke(request);
        RpcInvokeContext.getContext().put(RpcConstants.INTERNAL_KEY_PROVIDER_FILTER_END_TIME_NANO, System.nanoTime());
        calculateProviderFilterTime();
        return sofaResponse;
    }

    /**
     * Authorize the request before entering the provider filter chain.
     * A request method must be declared by an interface that is assignable
     * from the exported proxy interface, and when the bootstrap computed
     * methodsLimit the method must be explicitly allowed by include/exclude.
     * This blocks implementation-class internal methods and Object methods
     * even when a direct invoker is used without bootstrap initialization.
     */
    static boolean isMethodAllowed(ProviderConfig providerConfig, SofaRequest request) {
        if (providerConfig == null || request == null || request.getMethodName() == null) {
            return false;
        }
        Method method = request.getMethod();
        if (method == null) {
            return false;
        }
        Class<?> declaringClass = method.getDeclaringClass();
        if (declaringClass == null || !declaringClass.isInterface()) {
            return false;
        }
        try {
            Class<?> proxyClass = providerConfig.getProxyClass();
            if (proxyClass == null || !proxyClass.isInterface() || !proxyClass.isAssignableFrom(declaringClass)) {
                return false;
            }
        } catch (RuntimeException e) {
            return false;
        }
        Map<String, Boolean> methodsLimit = providerConfig.getMethodsLimit();
        if (methodsLimit != null) {
            return Boolean.TRUE.equals(methodsLimit.get(request.getMethodName()));
        }
        return true;
    }

    private void calculateProviderFilterTime() {
        // R10: Record provider filter execution time
        Long filterStartTime = (Long) RpcInvokeContext.getContext().get(
            RpcConstants.INTERNAL_KEY_PROVIDER_FILTER_START_TIME_NANO);
        Long filterEndTime = (Long) RpcInvokeContext.getContext().get(
            RpcConstants.INTERNAL_KEY_PROVIDER_FILTER_END_TIME_NANO);
        Long invokerStartTime = (Long) RpcInvokeContext.getContext().get(
            RpcConstants.INTERNAL_KEY_PROVIDER_INVOKE_START_TIME_NANO);
        Long invokerEndTime = (Long) RpcInvokeContext.getContext().get(
            RpcConstants.INTERNAL_KEY_PROVIDER_INVOKE_END_TIME_NANO);
        if (filterStartTime != null && filterEndTime != null && invokerStartTime != null && invokerEndTime != null) {
            RpcInvokeContext.getContext().put(RpcConstants.INTERNAL_KEY_SERVER_FILTER_TIME_NANO,
                filterEndTime - filterStartTime - (invokerEndTime - invokerStartTime));
        }
    }

    /**
     * @return the providerConfig
     */
    public ProviderConfig getProviderConfig() {
        return providerConfig;
    }
}
