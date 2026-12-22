/*
 * Copyright 2026 Red Hat, Inc. and/or its affiliates.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.mvel3.oopath;

import org.mvel3.trait.MetaModel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;

public final class Finder<T> implements Iterable<T> {

    private final Object root;
    private final PatternNFA nfa;
    private final Class<T> selectType;
    private final MetaModel metaModel;
    private final int limit;
    private final boolean dedup;

    public Finder(Object root, PatternNFA nfa, Class<T> selectType) {
        this(root, nfa, selectType, null, -1, false);
    }

    public Finder(Object root, PatternNFA nfa, Class<T> selectType, MetaModel metaModel) {
        this(root, nfa, selectType, metaModel, -1, false);
    }

    private Finder(Object root, PatternNFA nfa, Class<T> selectType, MetaModel metaModel, int limit, boolean dedup) {
        this.root = root;
        this.nfa = nfa;
        this.selectType = selectType;
        this.metaModel = metaModel;
        this.limit = limit;
        this.dedup = dedup;
    }

    public Finder<T> limit(int n) {
        return new Finder<>(root, nfa, selectType, metaModel, n, dedup);
    }

    public Finder<T> dedup() {
        return new Finder<>(root, nfa, selectType, metaModel, limit, true);
    }

    public List<T> toList() {
        List<T> result = new ArrayList<>();
        for (T item : this) {
            result.add(item);
        }
        return result;
    }

    public T first() {
        Iterator<T> it = iterator();
        return it.hasNext() ? it.next() : null;
    }

    public long count() {
        long c = 0;
        for (T ignored : this) {
            c++;
        }
        return c;
    }

    @Override
    public Iterator<T> iterator() {
        var engine = new GraphPatternEngine<>(nfa, selectType, metaModel);
        Iterator<T> base = engine.match(root);
        if (dedup) {
            base = new DedupIterator<>(base);
        }
        if (limit >= 0) {
            base = new LimitIterator<>(base, limit);
        }
        return base;
    }

    private static final class DedupIterator<T> implements Iterator<T> {
        private final Iterator<T> delegate;
        private final Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        private T next;

        DedupIterator(Iterator<T> delegate) {
            this.delegate = delegate;
            advance();
        }

        private void advance() {
            next = null;
            while (delegate.hasNext()) {
                T candidate = delegate.next();
                if (seen.add(candidate)) {
                    next = candidate;
                    return;
                }
            }
        }

        @Override
        public boolean hasNext() {
            return next != null;
        }

        @Override
        public T next() {
            if (next == null) throw new NoSuchElementException();
            T result = next;
            advance();
            return result;
        }
    }

    private static final class LimitIterator<T> implements Iterator<T> {
        private final Iterator<T> delegate;
        private final int limit;
        private int count;

        LimitIterator(Iterator<T> delegate, int limit) {
            this.delegate = delegate;
            this.limit = limit;
        }

        @Override
        public boolean hasNext() {
            return count < limit && delegate.hasNext();
        }

        @Override
        public T next() {
            if (!hasNext()) throw new NoSuchElementException();
            count++;
            return delegate.next();
        }
    }
}
