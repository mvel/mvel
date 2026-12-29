package com.acme.shop;

/** Types that lead out of a sandbox by what they extend. */
public final class Plugins {
    private Plugins() {}

    public static class Loader extends ClassLoader {
        @Override
        public Class<?> loadClass(String name) throws ClassNotFoundException {
            return super.loadClass(name);
        }
    }

    public static class Worker extends Thread {
        @Override
        public void run() {}
    }

    static class Hidden {
        public static class Inside {}
    }
}
