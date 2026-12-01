package com.moonDark.dungeon.chess;

import static com.moonDark.dungeon.chess.ChessPieceType.*;

/**
 * Состав раундов испытания «Расчёт» (геймкарта, раздел 5): учебный раунд,
 * затем пешки, конь, ладья, ферзь и комбинации. Каждый раунд — новый набор фигур.
 */
public final class CalculationRounds {

    private static final ChessPieceType[][] ROUNDS = {
            {PAWN, PAWN},                         // 1. учебный, с подсказкой
            {PAWN, PAWN, PAWN, PAWN},             // 2. пешки
            {KNIGHT, KNIGHT},                     // 3. конь
            {ROOK, ROOK},                         // 4. ладья
            {QUEEN, KNIGHT},                      // 5. ферзь
            {QUEEN, ROOK, KNIGHT, PAWN, PAWN}     // 6. комбинация
    };

    private CalculationRounds() {
    }

    public static int count() {
        return ROUNDS.length;
    }

    /** Фигуры раунда (нумерация с 1). Раунды после последнего повторяются без учебного. */
    public static ChessPieceType[] pieces(int round) {
        if (round <= ROUNDS.length) return ROUNDS[Math.max(1, round) - 1];
        int cycle = ROUNDS.length - 1;
        return ROUNDS[1 + (round - 2) % cycle];
    }

    public static boolean isTraining(int round) {
        return round == 1;
    }
}
