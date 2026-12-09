package com.codeitda.mycode;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StructuralChunkerTest {
    @Test void partitionsJavaWithoutLosingModuleCode() {
        String source = "package sample;\nclass Example {\n  void first() {\n    int n = 1;\n  }\n  void second() {\n    int n = 2;\n  }\n}\n";
        var parts = new StructuralChunker().split("owner", "repo", "Example.java", source);
        assertFalse(parts.isEmpty());
        assertEquals(1, parts.get(0).chunk().startLine());
        assertTrue(parts.stream().anyMatch(p -> p.chunk().code().contains("void first")));
        assertTrue(parts.stream().anyMatch(p -> p.chunk().code().contains("void second")));
        assertTrue(parts.stream().anyMatch(p -> p.chunk().code().contains("package sample")));
        for (int i = 1; i < parts.size(); i++)
            assertTrue(parts.get(i - 1).chunk().endLine() < parts.get(i).chunk().startLine());
    }
    @Test void unsupportedSqlUsesLineFallback() {
        var parts = new StructuralChunker().split("owner", "repo", "schema.sql", "CREATE TABLE items (id INT);");
        assertEquals("fallback", parts.get(0).nodeType());
        assertEquals(1, parts.get(0).chunk().startLine());
    }
    @Test void unicodeSourceKeepsSymbolAndLines() {
        String source = "// 한글 주석\nclass 이름 {\n  void 실행() {}\n}\n";
        var parts = new StructuralChunker().split("owner", "repo", "Example.java", source);
        assertTrue(parts.stream().anyMatch(part -> part.symbol().equals("이름")));
        assertTrue(parts.stream().anyMatch(part -> part.chunk().code().contains("실행")));
    }
    @Test void supportedLanguagesUseTheirNativeGrammars() {
        var examples = java.util.Map.ofEntries(
            java.util.Map.entry("a.java", "class A { void run() {} }"),
            java.util.Map.entry("a.py", "def run():\n    return 1\n"),
            java.util.Map.entry("a.js", "function run() { return 1; }"),
            java.util.Map.entry("a.jsx", "const view = <div>hello</div>;"),
            java.util.Map.entry("a.ts", "function run(): number { return 1; }"),
            java.util.Map.entry("a.tsx", "const view = <div>hello</div>;"),
            java.util.Map.entry("a.go", "package sample\nfunc run() int { return 1 }\n"),
            java.util.Map.entry("a.rs", "fn run() -> i32 { 1 }"),
            java.util.Map.entry("a.c", "int run(void) { return 1; }"),
            java.util.Map.entry("a.cpp", "int run() { return 1; }"),
            java.util.Map.entry("a.cs", "class A { int Run() { return 1; } }"),
            java.util.Map.entry("a.rb", "def run\n  1\nend\n"),
            java.util.Map.entry("a.php", "<?php function run() { return 1; }"),
            java.util.Map.entry("a.kt", "fun run(): Int { return 1 }"),
            java.util.Map.entry("a.swift", "func run() -> Int { return 1 }")
        );
        examples.forEach((path, code) -> {
            var parts = new StructuralChunker().split("owner", "repo", path, code);
            assertFalse(parts.isEmpty(), path);
            assertNotEquals("fallback", parts.get(0).nodeType(), path);
        });
    }
}
