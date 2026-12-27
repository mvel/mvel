/*
 * Copyright (c) 2020. Red Hat, Inc. and/or its affiliates.
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.mvel3.javacompiler;

/**
 * 
 * There are options to use various flavours of runtime compilers.
 * Apache JCI is used as the interface to all the runtime compilers.
 * 
 * You can also use the system property "drools.dialect.java.compiler" to set the desired compiler.
 * The valid values are "ECLIPSE" and "NATIVE" only.
 * 
 * drools.dialect.java.compiler = <ECLIPSE|NATIVE>
 * drools.dialect.java.compiler.lnglevel = <1.5|1.6>
 * 
 * The default compiler is Eclipse and the default lngLevel is 1.5.
 * The lngLevel will attempt to autodiscover your system using the 
 * system property "java.version"
 */
public class JavaConfiguration {

    public static final String JAVA_COMPILER_PROPERTY = "org.mvel.compiler";
    public static final String JAVA_LANG_LEVEL_PROPERTY = "org.mvel3.lnglevel";

    private String                      languageLevel;

    /** The newest Java whose syntax MVEL knows, and whose class files ASM reads. */
    private static final int NEWEST_LEVEL = 23;

    /** The level that is set with the system property, or else that of the running JVM. */
    public static String findJavaVersion() {
        return findJavaVersion( System.getProperty( JAVA_LANG_LEVEL_PROPERTY, System.getProperty("java.version") ) );
    }

    /** The language level for a Java version: "1.8" for "1.8.0_402", "17" for "17.0.9", "21" for "21-ea". */
    public static String findJavaVersion(String version) {
        String[] parts = version.split("[^0-9]");
        if (parts[0].equals("1") && parts.length > 1) {
            return "1." + parts[1];
        }
        return String.valueOf(Math.min(Integer.parseInt(parts[0]), NEWEST_LEVEL));
    }

    public String getJavaLanguageLevel() {
        return this.languageLevel;
    }

    /**
     * You cannot set language level below 1.5, as we need static imports, 1.5 is now the default.
     * @param languageLevel
     */
    public void setJavaLanguageLevel(final String languageLevel) {
        if ( !languageLevel.matches( "1\\.[5-8]|9|[1-9][0-9]" ) ) {
            throw new RuntimeException( "value '" + languageLevel + "' is not a valid language level" );
        }
        this.languageLevel = languageLevel;
    }

}
