package com.moonDark.client.domain;

import com.mojang.blaze3d.vertex.PoseStack;
import com.moonDark.MoonDark;
import com.moonDark.stats.ArmyManager;
import com.moonDark.client.gui.WarriorPreview;
import com.moonDark.domain.Building;
import com.moonDark.domain.BuildingType;
import com.moonDark.domain.DomainClientState;
import com.moonDark.domain.DomainManager;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Рабочие у зданий владений (правки 8): назначенные воины видны рядом со своим зданием и заняты делом.
 * Это клиентские «куклы» — модели воинов из записей коллекции без ИИ и без сущностей на сервере:
 * сервер не нагружается, мир не меняется.
 * <p>
 * Места работы берутся из того, что стоит в мире, а не из ручных координат: у Кузни — клетки возле
 * наковальни и печей, у Скриптория — у кафедр, у Казармы — у мишеней и чучел, у Шахты — путь по
 * рельсам в штольню и обратно, у Трансмутатора — ходка от машины к бочкам, в Замке — обход двора.
 * У стройки строители стоят по периметру лицом к ней. Так точки остаются верными при любом облике
 * уровня. На здание — не больше {@link #PER_BUILDING} кукол, видны в радиусе {@link #RANGE} блоков;
 * высокие модели уменьшаются до {@link #MAX_HEIGHT} блока, чтобы не перекрывать здания.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class DomainWorkersRender {

    private DomainWorkersRender() {
    }

    private static final int PER_BUILDING = 6;
    private static final double RANGE = 64;
    private static final float MAX_HEIGHT = 2.0F;
    private static final double WALK = 0.07;

    private static final WarriorPreview MODELS = new WarriorPreview();
    private static final Map<String, Puppet> PUPPETS = new HashMap<>();
    private static final Map<String, Spots> SPOTS = new HashMap<>();

    /** Места у здания: рабочие (стоять лицом к блоку) и проходные (ходить между ними). */
    private record Spots(long at, List<Work> work, List<Vec3> walk) {
    }

    private record Work(Vec3 pos, float yaw) {
    }

    /** Состояние одной куклы: путь, цель, взмах. */
    private static final class Puppet {
        Vec3 pos;
        Vec3 target;
        float yaw;
        int wait;
        int swingEvery;
        int routeIndex;
        boolean working;
        String key = "";
    }

    // ===== Такт: движение и взмахи =====

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !DomainManager.isDomainLevel(mc.level)) {
            if (!PUPPETS.isEmpty()) {
                PUPPETS.clear();
                SPOTS.clear();
            }
            return;
        }
        DomainManager.Plot plot = DomainClientState.plot();
        if (plot == null) return;
        BlockPos center = DomainClientState.center();
        Set<String> alive = new HashSet<>();
        var army = ArmyManager.getClientArmy(mc.player);
        long now = mc.level.getGameTime();
        for (Building b : plot.buildings.values()) {
            if (b.workers.isEmpty()) continue;
            BlockPos origin = b.origin(center);
            if (mc.player.distanceToSqr(Vec3.atCenterOf(origin)) > RANGE * RANGE * 2) continue;
            Spots spots = spots(mc.level, b, origin, now);
            int shown = Math.min(PER_BUILDING, b.workers.size());
            for (int i = 0; i < shown; i++) {
                Building.Worker w = b.workers.get(i);
                ShadowRecord record = army.getFromCollection(w.recordId());
                if (record == null) continue;
                LivingEntity model = MODELS.get(record);
                if (model == null) continue;
                String id = w.recordId();
                alive.add(id);
                Puppet p = PUPPETS.computeIfAbsent(id, k -> new Puppet());
                String key = b.id + ":" + b.level + ":" + b.constructing() + ":" + i;
                if (!key.equals(p.key) || p.pos == null) place(p, spots, i, key, mc.level);
                step(p, spots, i, mc.level);
                animate(model, p);
            }
        }
        PUPPETS.keySet().retainAll(alive);
        MODELS.retain(alive::contains);
    }

    /** Для сценариев: где стоят куклы — «ключ: x y z работает/гуляет». */
    public static String debugState() {
        StringBuilder sb = new StringBuilder();
        PUPPETS.forEach((id, p) -> sb.append(p.key).append(p.pos == null ? " нет места"
                : String.format(" %.1f %.1f %.1f %s", p.pos.x, p.pos.y, p.pos.z, p.working ? "работает" : "гуляет")).append("; "));
        return sb.length() == 0 ? "кукол нет" : sb.toString();
    }

    /** Новое место (здание сменило уровень, стройка закончилась, рабочих стало больше). */
    private static void place(Puppet p, Spots spots, int i, String key, Level level) {
        p.key = key;
        p.wait = 20 + i * 13;
        p.swingEvery = 14 + (i * 7) % 11;
        p.routeIndex = i;
        if (i < spots.work.size()) {
            Work w = spots.work.get(i);
            p.pos = w.pos;
            p.target = w.pos;
            p.yaw = w.yaw;
            p.working = true;
        } else if (!spots.walk.isEmpty()) {
            p.pos = spots.walk.get(i % spots.walk.size());
            p.target = p.pos;
            p.working = false;
        } else {
            p.pos = null;
        }
    }

    private static void step(Puppet p, Spots spots, int i, Level level) {
        if (p.pos == null) return;
        if (p.working) {
            // У работы — стоит; если рабочих мест больше одного у одной цели — изредка меняется с соседом
            p.target = p.pos;
            return;
        }
        if (p.pos.distanceToSqr(p.target) < 0.04) {
            if (--p.wait > 0) return;
            p.wait = 40 + level.random.nextInt(60);
            if (spots.walk.isEmpty()) return;
            // Следующая точка — только та, до которой путь свободен (не сквозь стены)
            int n = spots.walk.size();
            int start = level.random.nextInt(n);
            for (int k = 0; k < n; k++) {
                Vec3 next = spots.walk.get((start + k) % n);
                double dist = next.distanceTo(p.pos);
                if (dist < 1.5 || dist > 9 || !clearPath(level, p.pos, next)) continue;
                p.target = next;
                break;
            }
            return;
        }
        Vec3 d = p.target.subtract(p.pos);
        double len = d.length();
        Vec3 move = len <= WALK ? d : d.scale(WALK / len);
        p.pos = p.pos.add(move);
        p.yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
    }

    private static boolean clearPath(Level level, Vec3 a, Vec3 b) {
        int steps = (int) Math.ceil(a.distanceTo(b) * 2);
        for (int i = 1; i < steps; i++) {
            Vec3 v = a.lerp(b, i / (double) steps);
            BlockPos feet = BlockPos.containing(v.x, v.y + 0.1, v.z);
            if (!free(level, feet) || !free(level, feet.above())) return false;
        }
        return true;
    }

    /** Поставить модель в позу: позиция, поворот, шаг, взмах руки. */
    private static void animate(LivingEntity e, Puppet p) {
        if (p.pos == null) return;
        e.xo = e.getX();
        e.yo = e.getY();
        e.zo = e.getZ();
        e.xOld = e.xo;
        e.yOld = e.yo;
        e.zOld = e.zo;
        boolean first = e.getY() < -500;
        e.setPos(p.pos.x, p.pos.y, p.pos.z);
        if (first) {
            e.xo = e.xOld = p.pos.x;
            e.yo = e.yOld = p.pos.y;
            e.zo = e.zOld = p.pos.z;
        }
        e.yRotO = e.getYRot();
        e.yBodyRotO = e.yBodyRot;
        e.yHeadRotO = e.yHeadRot;
        float yaw = Mth.approachDegrees(e.getYRot(), p.yaw, 12);
        e.setYRot(yaw);
        e.yBodyRot = yaw;
        e.yHeadRot = yaw;
        double moved = Math.sqrt(Math.pow(e.getX() - e.xo, 2) + Math.pow(e.getZ() - e.zo, 2));
        e.walkAnimation.update(Math.min((float) moved * 4F, 1F), 0.4F);
        e.tickCount++;
        // Взмах: как LivingEntity.updateSwingTime, но без тика сущности
        e.oAttackAnim = e.attackAnim;
        if (p.working && !e.swinging && e.tickCount % p.swingEvery == 0) {
            e.swinging = true;
            e.swingTime = 0;
        }
        if (e.swinging) {
            e.swingTime++;
            if (e.swingTime >= 6) {
                e.swingTime = 0;
                e.swinging = false;
            }
        }
        e.attackAnim = e.swingTime / 6F;
    }

    // ===== Места работы =====

    private static Spots spots(Level level, Building b, BlockPos origin, long now) {
        String key = b.id + ":" + b.level + ":" + b.targetLevel + ":" + b.rotation;
        Spots cached = SPOTS.get(key);
        if (cached != null && now - cached.at < 40 && now >= cached.at) return cached;
        int hw = b.halfWidth(), hd = b.halfDepth();
        List<Work> work = new ArrayList<>();
        List<Vec3> walk = new ArrayList<>();
        if (b.constructing()) {
            // Строители по периметру снаружи, лицом к стройке, через равные промежутки
            List<BlockPos> ring = new ArrayList<>();
            for (int x = -hw - 1; x <= hw + 1; x++) {
                ring.add(origin.offset(x, 0, -hd - 1));
                ring.add(origin.offset(x, 0, hd + 1));
            }
            for (int z = -hd; z <= hd; z++) {
                ring.add(origin.offset(-hw - 1, 0, z));
                ring.add(origin.offset(hw + 1, 0, z));
            }
            int stepN = Math.max(1, ring.size() / PER_BUILDING);
            for (int i = 0; i < ring.size() && work.size() < PER_BUILDING; i += stepN) {
                BlockPos feet = ground(level, ring.get(i));
                if (feet == null) continue;
                work.add(new Work(Vec3.atBottomCenterOf(feet), yawTo(feet, origin)));
            }
        } else {
            Set<Block> targets = targets(b.type);
            Set<BlockPos> taken = new HashSet<>();
            for (int x = -hw - 1; x <= hw + 1 && work.size() < PER_BUILDING; x++)
                for (int z = -hd - 1; z <= hd + 1 && work.size() < PER_BUILDING; z++)
                    for (int y = 0; y <= 2; y++) {
                        BlockPos at = origin.offset(x, y, z);
                        if (!targets.contains(level.getBlockState(at).getBlock())) continue;
                        // Стоять рядом с рабочим блоком на свободной клетке, лицом к нему
                        for (Direction d : Direction.Plane.HORIZONTAL) {
                            BlockPos feet = ground(level, at.relative(d).atY(origin.getY()));
                            if (feet == null || !taken.add(feet)) continue;
                            work.add(new Work(Vec3.atBottomCenterOf(feet), yawTo(feet, at)));
                            break;
                        }
                        break;
                    }
            // Проходные клетки: свободные места у здания и внутри двора, по сетке через 3 блока
            for (int x = -hw - 1; x <= hw + 1; x += 3)
                for (int z = -hd - 1; z <= hd + 1; z += 3) {
                    BlockPos feet = ground(level, origin.offset(x, 0, z));
                    if (feet != null && !taken.contains(feet)) walk.add(Vec3.atBottomCenterOf(feet));
                }
            if (b.type == BuildingType.MINE) mineRoute(level, origin, hd, work);
        }
        Spots s = new Spots(now, work, walk);
        SPOTS.put(key, s);
        return s;
    }

    /** Шахта: забой — самая дальняя клетка штольни по рельсам, шахтёры стоят там лицом к скале. */
    private static void mineRoute(Level level, BlockPos origin, int hd, List<Work> work) {
        work.removeIf(w -> true);
        for (int z = -hd; z <= hd + 1; z++) {
            BlockPos feet = ground(level, origin.offset(0, 0, z));
            if (feet == null) continue;
            work.add(new Work(Vec3.atBottomCenterOf(feet), 180F)); // лицом на север, в забой
            break;
        }
        for (int z = -hd; z <= hd + 1 && work.size() < 3; z++) {
            for (int x = -1; x <= 1; x += 2) {
                BlockPos feet = ground(level, origin.offset(x, 0, z));
                if (feet != null && work.size() < 3) work.add(new Work(Vec3.atBottomCenterOf(feet), 180F));
            }
        }
    }

    /** Свободная клетка для ног рядом с {@code near} (±1 по высоте) или null. */
    private static BlockPos ground(Level level, BlockPos near) {
        for (int dy = 1; dy >= -1; dy--) {
            BlockPos feet = near.offset(0, dy, 0);
            if (free(level, feet) && free(level, feet.above()) && !level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()) {
                return feet;
            }
        }
        return null;
    }

    private static boolean free(Level level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        return s.getCollisionShape(level, pos).isEmpty() && s.getFluidState().isEmpty();
    }

    private static float yawTo(BlockPos from, BlockPos to) {
        return (float) (Mth.atan2(-(to.getX() - from.getX()), to.getZ() - from.getZ()) * Mth.RAD_TO_DEG);
    }

    /** Блоки, у которых работают в здании этого типа. */
    private static Set<Block> targets(BuildingType type) {
        return switch (type) {
            case FORGE -> Set.of(Blocks.ANVIL, Blocks.CHIPPED_ANVIL, Blocks.SMITHING_TABLE, Blocks.BLAST_FURNACE, Blocks.FURNACE, Blocks.GRINDSTONE);
            case SCRIPTORIUM -> Set.of(Blocks.LECTERN, Blocks.ENCHANTING_TABLE, Blocks.CARTOGRAPHY_TABLE);
            case BARRACKS -> Set.of(Blocks.TARGET, Blocks.HAY_BLOCK, Blocks.ANVIL);
            case ALTAR -> Set.of(Blocks.CRYING_OBSIDIAN, Blocks.RESPAWN_ANCHOR, Blocks.ENCHANTING_TABLE);
            case TRANSMUTER -> Set.of(Blocks.COPPER_BLOCK, Blocks.CUT_COPPER, Blocks.BARREL, Blocks.HOPPER);
            case MINE -> Set.of(Blocks.RAIL);
            case CASTLE -> Set.of(Blocks.LECTERN, Blocks.BARREL);
        };
    }

    // ===== Отрисовка =====

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || PUPPETS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        DomainManager.Plot plot = DomainClientState.plot();
        if (plot == null) return;
        var army = ArmyManager.getClientArmy(mc.player);
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (Map.Entry<String, Puppet> e : PUPPETS.entrySet()) {
            Puppet p = e.getValue();
            if (p.pos == null || p.pos.distanceToSqr(cam) > RANGE * RANGE) continue;
            ShadowRecord record = army.getFromCollection(e.getKey());
            if (record == null) continue;
            LivingEntity model = MODELS.get(record);
            if (model == null) continue;
            double x = Mth.lerp(partial, model.xo, model.getX()) - cam.x;
            double y = Mth.lerp(partial, model.yo, model.getY()) - cam.y;
            double z = Mth.lerp(partial, model.zo, model.getZ()) - cam.z;
            float k = model.getBbHeight() > MAX_HEIGHT ? MAX_HEIGHT / model.getBbHeight() : 1F;
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(model.getX(), model.getY() + 0.5, model.getZ()));
            pose.pushPose();
            pose.translate(x, y, z);
            pose.scale(k, k, k);
            try {
                dispatcher.render(model, 0, 0, 0, Mth.lerp(partial, model.yRotO, model.getYRot()), partial, pose, buffers, light);
            } catch (RuntimeException ex) {
                // Модель чужого мода не рисуется вне мира — не валить кадр
                MoonDark.LOGGER.debug("Рабочий {} не рисуется: {}", record.getId(), ex.toString());
            }
            pose.popPose();
        }
        buffers.endBatch();
    }
}
