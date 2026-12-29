package org.mvel3.sandbox;

/** What a script can only do if its policy enables it. */
public enum Feature {
    /** Variables and members whose type is not known until the script runs. */
    DYNAMIC,
    /** Classes, records, enums and interfaces declared by the script. */
    DECLARE_CLASSES,
    /** Lambdas and objects of the script that are passed to members of the host. */
    HOST_CALLBACKS
}
