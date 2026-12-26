/*
 * Copyright 2026 Red Hat, Inc. and/or its affiliates.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.mvel3.bytecode;

/**
 * Thrown while building the IR when the bytecode backend meets something it cannot compile yet, or cannot
 * resolve. No bytecode has been produced at that point, so the caller can compile the unit another way.
 */
public class UnsupportedConstructException extends RuntimeException {

    private final String construct;

    public UnsupportedConstructException(String construct, String detail) {
        super(detail == null || detail.isEmpty() ? construct : construct + ": " + detail);
        this.construct = construct;
    }

    public UnsupportedConstructException(String construct, String detail, Throwable cause) {
        super(detail == null || detail.isEmpty() ? construct : construct + ": " + detail, cause);
        this.construct = construct;
    }

    /** A short, stable name for what was not supported, for counting. */
    public String construct() {
        return construct;
    }
}
