package org.mvel3.sandbox;

/** What a policy can require of the environment that runs a script. */
public enum Guarantee {
    /** The script cannot fill the heap of the host or touch its classes. */
    SEPARATE_HEAP,
    /** The host has its thread back when the time is over, except while one of its own members runs. */
    HARD_STOP,
    /** The script's process has no network, no files and no other programs. */
    OS_CONFINED
}
