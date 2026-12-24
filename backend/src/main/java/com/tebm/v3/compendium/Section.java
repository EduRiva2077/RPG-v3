package com.tebm.v3.compendium;

/** Trecho de um livro sob um título. */
public record Section(String id, String source, String chapter, String title, String text, int page) {
}
