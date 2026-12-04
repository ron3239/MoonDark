package com.moonDark.dungeon.chess;

import static com.moonDark.dungeon.chess.ChessPieceType.*;

/**
 * Состав раундов испытания «Расчёт» (геймкарта, раздел 5). Фигуры <b>копятся</b>:
 * в каждом раунде на доску выходят новые, а прежние остаются и ходят снова.
 * Пешки идут к игроку и на последней горизонтали превращаются в ферзя.
 */
public final class CalculationRounds {

    /** Какие фигуры выходят на доску в начале раунда (нумерация с 1). */
    private static final ChessPieceType[][] ADDED = {
            {PAWN, PAWN},      // 1. учебный, с подсказкой
            {KNIGHT},          // 2. конь
            {ROOK, PAWN},      // 3. ладья
            {PAWN, PAWN},      // 4. пешки
            {QUEEN},           // 5. ферзь
            {KNIGHT}           // 6. второй конь
    };

    /** Больше фигур на доске не бывает (в бесконечном режиме тренировки). */
    public static final int MAX_PIECES = 12;

    private CalculationRounds() {
    }

    public static int count() {
        return ADDED.length;
    }

    /** Новые фигуры раунда. После последнего раунда (режим тренировки) добавляется по пешке. */
    public static ChessPieceType[] added(int round) {
        if (round <= ADDED.length) return ADDED[Math.max(1, round) - 1];
        return new ChessPieceType[]{PAWN};
    }

    /** Сколько фигур выйдет на доску к концу раунда (без учёта сбитых и превращённых). */
    public static int totalBy(int round) {
        int n = 0;
        for (int r = 1; r <= round; r++) n += added(r).length;
        return Math.min(n, MAX_PIECES);
    }

    public static boolean isTraining(int round) {
        return round == 1;
    }
}
