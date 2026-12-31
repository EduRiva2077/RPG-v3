package com.tebm.v3;

import java.nio.file.Files;
import java.nio.file.Path;

public final class Books {

    public static final Path FOLDER = Path.of("../livros");

    private Books() {
    }

    static boolean present() {
        return Files.isRegularFile(FOLDER.resolve("source/livro-do-jogador-5e-2014.md"));
    }
}
