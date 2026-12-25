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

import com.caucho.hessian.io.AbstractHessianInput;
import com.caucho.hessian.io.Deserializer;

import java.io.IOException;

/**
 * Deserializer wrapper that validates the declared list/array length before
 * delegating to the wrapped deserializer (which may pre-allocate an array).
 */
public class LengthLimitedDeserializer implements Deserializer {

    private final Deserializer delegate;

    public LengthLimitedDeserializer(Deserializer delegate) {
        this.delegate = delegate;
    }

    @Override
    public Class getType() {
        return delegate.getType();
    }

    @Override
    public Object readObject(AbstractHessianInput in) throws IOException {
        return delegate.readObject(in);
    }

    @Override
    public Object readObject(AbstractHessianInput in, String[] fieldNames) throws IOException {
        return delegate.readObject(in, fieldNames);
    }

    @Override
    public Object readMap(AbstractHessianInput in) throws IOException {
        return delegate.readMap(in);
    }

    @Override
    public Object readList(AbstractHessianInput in, int length) throws IOException {
        HessianDecodeLimits.checkCollectionLength(length);
        return delegate.readList(in, length);
    }

    @Override
    public Object readLengthList(AbstractHessianInput in, int length) throws IOException {
        HessianDecodeLimits.checkCollectionLength(length);
        return delegate.readLengthList(in, length);
    }
}
