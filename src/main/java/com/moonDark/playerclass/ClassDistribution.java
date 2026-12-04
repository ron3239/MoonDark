package com.moonDark.playerclass;

/**
 * Сколько игроков может занимать один класс в мире (конфиг {@code classes.distribution}).
 */
public enum ClassDistribution {
    /** Каждый класс доступен только одному игроку. */
    UNIQUE,
    /** У каждого класса свой лимит из конфига ({@code classes.limits}). */
    LIMITED,
    /** Число игроков одного класса не ограничено. */
    UNLIMITED
}
