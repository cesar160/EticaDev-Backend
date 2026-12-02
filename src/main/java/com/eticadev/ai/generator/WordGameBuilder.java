package com.eticadev.ai.generator;

import com.eticadev.ai.exception.AiGenerationException;
import com.eticadev.ai.validation.GeneratedActivityValidator.ValidatedTerm;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Constructor determinista de tableros de Sopa de Letras y metadatos de Ahorcado.
 * Garantiza que todas las palabras objetivo existan realmente en la cuadrícula generada.
 */
@Component
public class WordGameBuilder {

    private static final String FILLER_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final int DEFAULT_MAX_MISTAKES = 5;
    private static final int[][] DIRECTIONS = {
            {0, 1},   // Horizontal derecha
            {1, 0},   // Vertical abajo
            {1, 1},   // Diagonal abajo-derecha
            {0, -1},  // Horizontal izquierda
            {-1, 0},  // Vertical arriba
            {1, -1}   // Diagonal abajo-izquierda
    };

    public record WordSearchBoard(List<List<String>> cells, int size) {
    }

    public record HangmanPuzzle(String id, String hint, int wordLength, int maxMistakes) {
    }

    public WordSearchBoard buildWordSearch(List<ValidatedTerm> terms) {
        if (terms == null || terms.isEmpty()) {
            throw new AiGenerationException("No hay términos para construir la sopa de letras.");
        }

        int maxWordLen = terms.stream()
                .mapToInt(t -> t.word().length())
                .max()
                .orElse(8);
        int size = Math.max(10, Math.min(14, maxWordLen + 2));

        // Ordenar por longitud descendente facilita la colocación sin colisiones
        List<String> sortedWords = terms.stream()
                .map(ValidatedTerm::word)
                .sorted(Comparator.comparingInt(String::length).reversed())
                .toList();

        long seed = sortedWords.hashCode();
        Random random = new Random(seed);
        char[][] grid = new char[size][size];

        for (String word : sortedWords) {
            if (!placeWord(grid, size, word, random)) {
                throw new AiGenerationException("No fue posible ubicar todas las palabras en la sopa de letras.");
            }
        }

        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (grid[r][c] == '\0') {
                    grid[r][c] = FILLER_ALPHABET.charAt(random.nextInt(FILLER_ALPHABET.length()));
                }
            }
        }

        for (String word : sortedWords) {
            if (!containsWord(grid, size, word)) {
                throw new AiGenerationException("Fallo en verificación de solubilidad de la sopa de letras.");
            }
        }

        List<List<String>> cells = new ArrayList<>(size);
        for (int r = 0; r < size; r++) {
            List<String> row = new ArrayList<>(size);
            for (int c = 0; c < size; c++) {
                row.add(String.valueOf(grid[r][c]));
            }
            cells.add(row);
        }

        return new WordSearchBoard(cells, size);
    }

    public List<HangmanPuzzle> buildHangmanPuzzles(List<ValidatedTerm> terms) {
        if (terms == null || terms.isEmpty()) {
            throw new AiGenerationException("No hay términos para construir el juego de ahorcado.");
        }
        List<HangmanPuzzle> puzzles = new ArrayList<>(terms.size());
        for (int i = 0; i < terms.size(); i++) {
            ValidatedTerm term = terms.get(i);
            puzzles.add(new HangmanPuzzle("h" + i, term.hint(), term.word().length(), DEFAULT_MAX_MISTAKES));
        }
        return puzzles;
    }

    private boolean placeWord(char[][] grid, int size, String word, Random random) {
        // Intentos aleatorios primero
        for (int attempt = 0; attempt < 150; attempt++) {
            int[] dir = DIRECTIONS[random.nextInt(DIRECTIONS.length)];
            int row = random.nextInt(size);
            int col = random.nextInt(size);
            if (canPlace(grid, size, word, row, col, dir[0], dir[1])) {
                writeWord(grid, word, row, col, dir[0], dir[1]);
                return true;
            }
        }
        // Respaldo determinista recorriendo todas las celdas y direcciones
        for (int[] dir : DIRECTIONS) {
            for (int r = 0; r < size; r++) {
                for (int c = 0; c < size; c++) {
                    if (canPlace(grid, size, word, r, c, dir[0], dir[1])) {
                        writeWord(grid, word, r, c, dir[0], dir[1]);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean canPlace(char[][] grid, int size, String word, int row, int col, int dRow, int dCol) {
        int endRow = row + dRow * (word.length() - 1);
        int endCol = col + dCol * (word.length() - 1);
        if (endRow < 0 || endRow >= size || endCol < 0 || endCol >= size) {
            return false;
        }
        for (int i = 0; i < word.length(); i++) {
            char existing = grid[row + dRow * i][col + dCol * i];
            if (existing != '\0' && existing != word.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    private void writeWord(char[][] grid, String word, int row, int col, int dRow, int dCol) {
        for (int i = 0; i < word.length(); i++) {
            grid[row + dRow * i][col + dCol * i] = word.charAt(i);
        }
    }

    private boolean containsWord(char[][] grid, int size, String word) {
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                for (int[] dir : DIRECTIONS) {
                    if (matchesAt(grid, size, word, r, c, dir[0], dir[1])) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean matchesAt(char[][] grid, int size, String word, int row, int col, int dRow, int dCol) {
        int endRow = row + dRow * (word.length() - 1);
        int endCol = col + dCol * (word.length() - 1);
        if (endRow < 0 || endRow >= size || endCol < 0 || endCol >= size) {
            return false;
        }
        for (int i = 0; i < word.length(); i++) {
            if (grid[row + dRow * i][col + dCol * i] != word.charAt(i)) {
                return false;
            }
        }
        return true;
    }
}
