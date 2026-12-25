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

import com.alipay.sofa.rpc.log.Logger;
import com.alipay.sofa.rpc.log.LoggerFactory;

import java.util.concurrent.Executor;

/**
 * Executor wrapper that isolates any Throwable (including Error such as
 * OutOfMemoryError) raised by a gRPC task so the shared worker thread survives.
 */
public class ExceptionCatchingExecutor implements Executor {

    private static final Logger LOGGER = LoggerFactory.getLogger(ExceptionCatchingExecutor.class);

    private final Executor      delegate;

    public ExceptionCatchingExecutor(Executor delegate) {
        this.delegate = delegate;
    }

    @Override
    public void execute(final Runnable command) {
        delegate.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    command.run();
                } catch (Throwable t) {
                    try {
                        LOGGER.error("Uncaught throwable in triple server task, worker thread kept alive", t);
                    } catch (Throwable ignore) {
                        // never let logging failure kill the worker thread
                    }
                }
            }
        });
    }
}
