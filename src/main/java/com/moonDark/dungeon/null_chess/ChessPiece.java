package com.moonDark.dungeon.null_chess;

public enum ChessPiece {
    PAWN("Пешка", 1),
    QUEEN("Ладья", 3),
    KNIGHT("Конь", 2);

    private final String name;
    private final int difficultyWeight; // Вес для расчета количества

    ChessPiece(String name, int difficultyWeight) {
        this.name = name;
        this.difficultyWeight = difficultyWeight;
    }

    public String getName() { return name; }
    public int getDifficultyWeight() { return difficultyWeight; }
}