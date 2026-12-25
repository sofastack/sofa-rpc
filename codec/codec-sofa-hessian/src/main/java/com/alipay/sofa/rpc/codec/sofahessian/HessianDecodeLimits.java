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
package com.alipay.sofa.rpc.codec.sofahessian;

import com.alipay.sofa.rpc.common.RpcConfigs;
import com.alipay.sofa.rpc.common.RpcOptions;
import com.caucho.hessian.io.HessianProtocolException;

/**
 * Bounds the declared element count of hessian collections/arrays before the
 * deserializer pre-allocates the backing array.
 */
public final class HessianDecodeLimits {

    private static final int                  DEFAULT_PAYLOAD_MAX   = 8 * 1024 * 1024;
    private static final ThreadLocal<Integer> MAX_COLLECTION_LENGTH = new ThreadLocal<Integer>();

    private HessianDecodeLimits() {
    }

    /**
     * Set the per-decode upper bound (normally the size of the request body being decoded).
     */
    public static void setMaxCollectionLength(int maxCollectionLength) {
        MAX_COLLECTION_LENGTH.set(maxCollectionLength);
    }

    /**
     * Clear the per-decode bound.
     */
    public static void clear() {
        MAX_COLLECTION_LENGTH.remove();
    }

    /**
     * Validate a wire-declared collection/array length.
     */
    public static void checkCollectionLength(int length) throws HessianProtocolException {
        if (length < 0) {
            throw new HessianProtocolException("Illegal hessian collection length: " + length);
        }
        Integer configuredMax = MAX_COLLECTION_LENGTH.get();
        int max = configuredMax == null ? 0 : configuredMax;
        if (max <= 0) {
            max = RpcConfigs.getIntValue(RpcOptions.TRANSPORT_PAYLOAD_MAX);
            if (max <= 0) {
                max = DEFAULT_PAYLOAD_MAX;
            }
        }
        if (length > max) {
            throw new HessianProtocolException("Hessian collection length " + length
                + " exceeds maximum allowed " + max);
        }
    }
}
