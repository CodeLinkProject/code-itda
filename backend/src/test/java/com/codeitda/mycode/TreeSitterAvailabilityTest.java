package com.codeitda.mycode;

import org.junit.jupiter.api.Test;
import org.treesitter.TSParser;
import org.treesitter.TreeSitterJava;
import org.treesitter.TreeSitterPython;
import org.treesitter.TreeSitterJavascript;

import static org.junit.jupiter.api.Assertions.*;

class TreeSitterAvailabilityTest {
    @Test
    void nativeParsersLoadAndParseOnCurrentPlatform() {
        var parser = new TSParser();
        assertTrue(parser.setLanguage(new TreeSitterJava()));
        assertFalse(parser.parseString(null, "class Example { void run() {} }").getRootNode().hasError());
        assertTrue(parser.setLanguage(new TreeSitterPython()));
        assertFalse(parser.parseString(null, "def run():\n    return 1\n").getRootNode().hasError());
        assertTrue(parser.setLanguage(new TreeSitterJavascript()));
        assertFalse(parser.parseString(null, "function run() { return 1; }").getRootNode().hasError());
    }
}
