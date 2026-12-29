package org.mvel3.sandbox.runtime;

import java.util.Deque;
import java.util.Iterator;

/** What a deque has beyond a collection, for reading. An interface, since a {@code LinkedList} is a list as well. */
interface HostEnds<E> extends Deque<E>, HostView {

    Boundary boundary();

    private Deque<?> deque() {
        boundary().meter.step();
        boundary().meter.checkTime();
        return (Deque<?>) host();
    }

    @SuppressWarnings("unchecked")
    private E enter(Object element) {
        return (E) boundary().enter(element);
    }

    @Override
    default E getFirst() {
        return enter(deque().getFirst());
    }

    @Override
    default E getLast() {
        return enter(deque().getLast());
    }

    @Override
    default E peekFirst() {
        return enter(deque().peekFirst());
    }

    @Override
    default E peekLast() {
        return enter(deque().peekLast());
    }

    @Override
    default E element() {
        return getFirst();
    }

    @Override
    default E peek() {
        return peekFirst();
    }

    @Override
    default Iterator<E> descendingIterator() {
        return new HostCollection.Items<>(boundary(), deque().descendingIterator(), Boundary.isFast(host()));
    }

    @Override
    default void addFirst(E element) {
        throw HostView.readOnly();
    }

    @Override
    default void addLast(E element) {
        throw HostView.readOnly();
    }

    @Override
    default boolean offerFirst(E element) {
        throw HostView.readOnly();
    }

    @Override
    default boolean offerLast(E element) {
        throw HostView.readOnly();
    }

    @Override
    default boolean offer(E element) {
        throw HostView.readOnly();
    }

    @Override
    default void push(E element) {
        throw HostView.readOnly();
    }

    @Override
    default E removeFirst() {
        throw HostView.readOnly();
    }

    @Override
    default E removeLast() {
        throw HostView.readOnly();
    }

    @Override
    default E pollFirst() {
        throw HostView.readOnly();
    }

    @Override
    default E pollLast() {
        throw HostView.readOnly();
    }

    @Override
    default E remove() {
        throw HostView.readOnly();
    }

    @Override
    default E poll() {
        throw HostView.readOnly();
    }

    @Override
    default E pop() {
        throw HostView.readOnly();
    }

    @Override
    default boolean removeFirstOccurrence(Object object) {
        throw HostView.readOnly();
    }

    @Override
    default boolean removeLastOccurrence(Object object) {
        throw HostView.readOnly();
    }

    final class OfDeque<E> extends HostCollection<E> implements HostEnds<E> {

        OfDeque(Boundary boundary, Deque<?> host) {
            super(boundary, host);
        }

        @Override
        public Boundary boundary() {
            return boundary;
        }
    }

    /** For {@code LinkedList}. */
    final class OfList<E> extends HostList<E> implements HostEnds<E> {

        OfList(Boundary boundary, java.util.List<?> host) {
            super(boundary, host);
        }

        @Override
        public Boundary boundary() {
            return boundary;
        }

        // Since Java 21, List has these as well, so an inherited one would be ambiguous there.

        @Override
        public E getFirst() {
            return HostEnds.super.getFirst();
        }

        @Override
        public E getLast() {
            return HostEnds.super.getLast();
        }

        @Override
        public void addFirst(E element) {
            HostEnds.super.addFirst(element);
        }

        @Override
        public void addLast(E element) {
            HostEnds.super.addLast(element);
        }

        @Override
        public E removeFirst() {
            return HostEnds.super.removeFirst();
        }

        @Override
        public E removeLast() {
            return HostEnds.super.removeLast();
        }
    }
}
