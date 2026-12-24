package com.moonDark.client.sword;

import com.moonDark.MoonDark;
import com.moonDark.item.MoonDark.MoonDarkSword;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Движение руки с мечом Монарха от первого и третьего лица. Игра наносит урон в самом начале взмаха,
 * поэтому замах занимает один тик, а клинок проходит цель на втором–третьем: удар видно тогда же, когда
 * он засчитан. Удары идут связкой: рубящий справа, обратный слева, сверху; частые взмахи (добыча блока,
 * щелчки без зарядки) — короткие. ПКМ (Рокировка) — меч вытянут к цели, отпускание — выпад.
 * <p>
 * Поза складывается из ключей: рука (повороты плеча, градусы, как у модели игрока), корпус и кисть.
 * Плавание, полёт, сон и вторая рука остаются за игрой.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class SwordMotion {

    /**
     * Ключ: время 0…1, первое лицо — место кулака (x вправо, y вверх, z на себя) и рука, третье лицо —
     * рука и поворот корпуса; кисть: наклон меча от перпендикуляра к руке (−90 — вдоль руки) и поворот вокруг руки.
     */
    private record Key(float t, float[] v) {
    }

    private static final int FX = 0, FY = 1, FZ = 2, F_ARM = 3, F_WRIST = 6, T_ARM = 8, T_BODY = 11, T_WRIST = 12, SIZE = 14;

    private static Key key(float t, double fx, double fy, double fz, double ax, double ay, double az, double tilt, double roll,
                           double tx, double ty, double tz, double body, double tTilt, double tRoll) {
        return new Key(t, new float[]{(float) fx, (float) fy, (float) fz, (float) ax, (float) ay, (float) az, (float) tilt, (float) roll,
                (float) tx, (float) ty, (float) tz, (float) body, (float) tTilt, (float) tRoll});
    }

    /** Меч наготове: отсюда начинается и сюда возвращается каждый взмах первого лица. */
    private static final Key READY = key(0, 0.50, -0.50, -0.90, -105, -14, 0, -38, 14, -18, 0, 0, 0, 0, 0);

    enum Move {
        /** Справа сверху — влево вниз. */
        SLASH(10,
                key(0.10F, 0.60, -0.16, -0.80, -138, 14, 8, -12, 20, -150, 28, 18, 24, 0, 0),
                key(0.26F, 0.14, -0.22, -1.02, -98, -24, 0, -50, 36, -92, -8, 0, -8, -62, 25),
                key(0.42F, -0.30, -0.46, -0.92, -80, -52, 0, -62, 60, -40, -48, -8, -32, -80, 35),
                key(0.60F, -0.28, -0.56, -0.86, -78, -50, 0, -62, 52, -32, -46, -8, -30, -70, 30)),
        /** Обратный: слева — вправо. */
        BACKHAND(10,
                key(0.10F, -0.24, -0.34, -0.82, -98, -58, 0, -26, 70, -84, -62, 0, -28, -18, 80),
                key(0.26F, 0.14, -0.28, -1.04, -94, -16, 0, -70, 34, -88, -14, 0, 0, -66, 86),
                key(0.42F, 0.62, -0.34, -0.86, -92, 24, 0, -52, -62, -82, 46, 6, 28, -80, 88),
                key(0.60F, 0.66, -0.44, -0.80, -92, 24, 0, -46, -54, -70, 44, 8, 24, -70, 80)),
        /** Сверху вниз. */
        CLEAVE(11,
                key(0.10F, 0.36, -0.12, -0.86, -140, -4, 0, -20, 0, -172, -6, 6, 10, 10, 0),
                key(0.26F, 0.24, -0.20, -1.04, -102, -8, 0, -42, 0, -94, -8, 0, -6, -60, 0),
                key(0.42F, 0.18, -0.58, -0.94, -72, -10, 0, -58, 0, -34, -14, 0, -12, -82, 0),
                key(0.60F, 0.18, -0.64, -0.90, -72, -10, 0, -58, 0, -28, -14, 0, -10, -74, 0)),
        /** Короткий удар: добыча и частые щелчки. */
        CHOP(6,
                key(0.14F, 0.46, -0.32, -0.86, -124, -8, 0, -20, 10, -108, 0, 4, 8, -6, 0),
                key(0.40F, 0.32, -0.42, -1.00, -92, -16, 0, -52, 10, -62, -12, 0, -8, -52, 0),
                key(0.60F, 0.34, -0.48, -0.96, -92, -16, 0, -52, 12, -52, -10, 0, -6, -44, 0)),
        /** Выпад при отпускании Рокировки. */
        THRUST(8,
                key(0.12F, 0.34, -0.36, -0.72, -92, -6, 0, -84, 0, -64, 14, 0, 22, -72, 0),
                key(0.32F, 0.16, -0.26, -1.24, -92, -10, 0, -88, 0, -92, -8, 0, -26, -88, 0),
                key(0.60F, 0.18, -0.30, -1.16, -92, -10, 0, -86, 0, -84, -6, 0, -20, -82, 0));

        final int ticks;
        final Key[] keys;

        Move(int ticks, Key... keys) {
            this.ticks = ticks;
            this.keys = keys;
        }
    }

    /** Меч вытянут к цели, пока держат ПКМ. */
    private static final float[] AIM = key(0, 0.36, -0.34, -0.92, -92, -8, 0, -80, 0, -88, -6, 0, 12, -84, 0).v;

    private static final class State {
        Move move;
        int age, combo, sinceSwing = 100, lastSwingTime, held, aim;
        boolean swinging, using;
        /** Поза, из которой начат взмах: новый взмах не дёргает руку. */
        float[] from;
    }

    private static final Map<Player, State> STATES = new WeakHashMap<>();
    /** Проверкам: остановить движение на доле взмаха (−1 — не останавливать). */
    public static float frozen = -1;
    public static int frozenMove;

    private SwordMotion() {
    }

    static boolean holds(Player player) {
        return player.getMainHandItem().getItem() instanceof MoonDarkSword;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        for (Player player : mc.level.players()) {
            if (!holds(player)) {
                STATES.remove(player);
                continue;
            }
            State s = STATES.computeIfAbsent(player, p -> new State());
            s.held++;
            s.sinceSwing++;
            s.age++;
            boolean using = player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND;
            s.aim = using ? Math.min(5, s.aim + 1) : 0;
            boolean main = player.swinging && player.swingingArm == InteractionHand.MAIN_HAND;
            if (s.using && !using) start(player, s, Move.THRUST);
            else if (main && (!s.swinging || player.swingTime < s.lastSwingTime)) {
                boolean quick = s.sinceSwing < 8;
                start(player, s, quick ? Move.CHOP : Move.values()[s.combo++ % 3]);
                s.sinceSwing = 0;
            } else if (s.move != null && s.age >= s.move.ticks) s.move = null;
            if (s.sinceSwing > 30) s.combo = 0;
            s.using = using;
            s.swinging = main;
            s.lastSwingTime = player.swingTime;
        }
    }

    private static void start(Player player, State s, Move move) {
        s.from = s.move != null || s.using ? sample(s, 0) : null;
        s.move = move;
        s.age = 0;
    }

    /** Значения позы сейчас или null — меч просто в руке. */
    private static float[] sample(State s, float partial) {
        if (frozen >= 0) return at(Move.values()[frozenMove], frozen, null);
        if (s.aim > 0) return blend(READY.v, AIM, smooth(Math.min(1, (s.aim - 1 + partial) / 4F)));
        if (s.move == null) return READY.v;
        return at(s.move, Math.min(1, (s.age + partial) / s.move.ticks), s.from);
    }

    private static float smooth(float t) {
        return t * t * (3 - 2 * t);
    }

    private static float[] blend(float[] a, float[] b, float k) {
        float[] out = new float[SIZE];
        for (int i = 0; i < SIZE; i++) out[i] = Mth.lerp(k, a[i], b[i]);
        return out;
    }

    /** Плавная кривая через ключи: скорость не обрывается на середине удара. */
    private static float[] at(Move move, float t, @Nullable float[] from) {
        int n = move.keys.length + 2;
        Key first = new Key(0, from == null ? READY.v : from), last = new Key(1, READY.v);
        int i = 0;
        while (i < n - 2 && t > time(move, first, last, i + 1).t) i++;
        Key a = time(move, first, last, i), b = time(move, first, last, i + 1);
        Key p = i == 0 ? null : time(move, first, last, i - 1), q = i + 2 < n ? time(move, first, last, i + 2) : null;
        float h = b.t - a.t, u = Mth.clamp((t - a.t) / h, 0, 1), u2 = u * u, u3 = u2 * u;
        float[] out = new float[SIZE];
        for (int c = 0; c < SIZE; c++) {
            float ma = p == null ? 0 : (b.v[c] - p.v[c]) / (b.t - p.t), mb = q == null ? 0 : (q.v[c] - a.v[c]) / (q.t - a.t);
            out[c] = (2 * u3 - 3 * u2 + 1) * a.v[c] + (u3 - 2 * u2 + u) * h * ma + (3 * u2 - 2 * u3) * b.v[c] + (u3 - u2) * h * mb;
        }
        return out;
    }

    private static Key time(Move move, Key first, Key last, int i) {
        return i == 0 ? first : i > move.keys.length ? last : move.keys[i - 1];
    }

    // ===== Первое лицо =====

    /** Поза руки первого лица: место кулака, повороты руки, кисть; {@code raise} — меч ещё поднимается в руку. */
    record View(float x, float y, float z, float ax, float ay, float az, float tilt, float roll) {
    }

    static View first(Player player, float partial, float equip) {
        State s = STATES.computeIfAbsent(player, p -> new State());
        float[] v = sample(s, partial);
        // Игра опускает предмет после каждого удара, пока копится замах; здесь меч ведёт сама поза,
        // поэтому опускание берём только при смене предмета
        float low = frozen >= 0 ? 0 : s.held > 8 && holds(player) ? 0 : equip;
        return new View(v[FX], v[FY] - low * 0.9F, v[FZ], v[F_ARM], v[F_ARM + 1], v[F_ARM + 2], v[F_WRIST], v[F_WRIST + 1]);
    }

    // ===== Третье лицо =====

    private static boolean gameOwnsPose(Player player) {
        return player.isVisuallySwimming() || player.isFallFlying() || player.isSleeping() || player.isAutoSpinAttack();
    }

    /** Насколько поза меча сейчас вытесняет обычную (0 — рукой управляет игра). */
    private static float weight(State s, float partial) {
        if (frozen >= 0) return 1;
        if (s.aim > 0) return smooth(Math.min(1, (s.aim - 1 + partial) / 4F));
        if (s.move == null) return 0;
        float t = Math.min(1, (s.age + partial) / s.move.ticks);
        return Math.min(s.from == null ? Mth.clamp(t / 0.08F, 0, 1) : 1, smooth(Mth.clamp((1 - t) / 0.4F, 0, 1)));
    }

    /** Поставить руки и корпус игрока. @return false — пусть анимирует игра */
    public static boolean poseBody(HumanoidModel<?> model, AbstractClientPlayer player) {
        State s = STATES.get(player);
        if (s == null || !holds(player) || gameOwnsPose(player) || player.swinging && player.swingingArm == InteractionHand.OFF_HAND) return false;
        float partial = partial(), w = weight(s, partial);
        if (w <= 0) return false;
        float[] v = sample(s, partial);
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        float m = left ? -1 : 1, rad = Mth.DEG_TO_RAD;
        ModelPart arm = left ? model.leftArm : model.rightArm, off = left ? model.rightArm : model.leftArm;
        float body = v[T_BODY] * rad * w;
        model.body.yRot = body * m;
        arm.z = Mth.sin(body) * 5;
        arm.x = -Mth.cos(body) * 5 * m;
        off.z = -Mth.sin(body) * 5;
        off.x = Mth.cos(body) * 5 * m;
        // Прицел и удары следуют за взглядом по высоте
        float look = model.head.xRot * 0.6F;
        arm.xRot = Mth.lerp(w, arm.xRot, v[T_ARM] * rad + look);
        arm.yRot = Mth.lerp(w, arm.yRot, (v[T_ARM + 1] * rad + body + model.head.yRot * m * 0.5F) * m);
        arm.zRot = Mth.lerp(w, arm.zRot, v[T_ARM + 2] * rad * m);
        off.yRot += body * m;
        off.xRot += body * 0.8F;
        off.zRot -= Math.abs(body) * 0.35F * m;
        return true;
    }

    /** Кисть третьего лица: наклон и поворот меча, градусы; null — без изменений. */
    @Nullable
    public static float[] wrist(Player player) {
        State s = STATES.get(player);
        if (s == null || !holds(player) || gameOwnsPose(player)) return null;
        float partial = partial(), w = weight(s, partial);
        if (w <= 0) return null;
        float[] v = sample(s, partial);
        return new float[]{v[T_WRIST] * w, v[T_WRIST + 1] * w * (player.getMainArm() == HumanoidArm.LEFT ? -1 : 1)};
    }

    private static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
    }
}
