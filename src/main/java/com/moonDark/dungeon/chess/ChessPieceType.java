package com.moonDark.dungeon.chess;

public enum ChessPieceType {
    /** Падает сверху на свою клетку: опасна вся клетка падения. */
    PAWN,
    /** Прямая линия до края доски. */
    ROOK,
    /** Буква «Г», сначала длинное плечо. */
    KNIGHT,
    /** Прямая или диагональ до края доски. */
    QUEEN
}
