package com.moonDark.client.domain;

import com.moonDark.MoonDark;
import com.moonDark.domain.DomainClientState;
import com.moonDark.domain.DomainManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.jetbrains.annotations.Nullable;

/**
 * Режим камеры сверху во владениях (правки 7: «камера как в Reign of Nether»). Камера — клиентская
 * сущность-маркер, которой управляет игрок: WASD и край экрана двигают, колесо приближает, Q/E и
 * средняя кнопка мыши поворачивают. Тело игрока стоит на площадке над Замком и не рисуется, рука
 * и обычный HUD скрыты. Поле зрения постоянное: так луч от мыши в мир считается без матриц кадра.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class DomainRts {

    public static final float FOV = 60F;
    static final float MIN_ZOOM = 12F, MAX_ZOOM = 95F;

    private static boolean active;
    @Nullable
    private static Marker camera;
    /** Точка на полу, на которую смотрит камера, и её сглаженная копия. */
    static double focusX, focusZ;
    private static double shownX, shownZ;
    static float yaw = 180F, pitch = 58F, zoom = 42F;
    private static float shownYaw = 180F, shownPitch = 58F, shownZoom = 42F;
    private static long lastFrame;

    private DomainRts() {
    }

    public static boolean active() {
        return active;
    }

    /** Пришло состояние владений: включить или выключить режим. */
    public static void onState() {
        Minecraft mc = Minecraft.getInstance();
        boolean want = DomainClientState.rts();
        if (want && !active) start(mc);
        else if (!want && active) stop(mc);
        if (active && !(mc.screen instanceof DomainScreen) && mc.screen == null) mc.setScreen(new DomainScreen());
        if (mc.screen instanceof DomainScreen screen) screen.onState();
    }

    private static void start(Minecraft mc) {
        if (mc.level == null) return;
        active = true;
        BlockPos c = DomainClientState.center();
        focusX = shownX = c.getX() + 0.5;
        focusZ = shownZ = c.getZ() + 0.5;
        yaw = shownYaw = 180F; // ворота Замка (юг) к игроку
        pitch = shownPitch = 58F;
        zoom = 60F;
        shownZoom = MAX_ZOOM; // въезд камеры сверху
        camera = new Marker(EntityType.MARKER, mc.level);
        place(camera);
        mc.setCameraEntity(camera);
        DomainAppear.start(mc);
        DomainScreen.entered();
        mc.setScreen(new DomainScreen());
        lastFrame = System.nanoTime();
    }

    static void stop(Minecraft mc) {
        active = false;
        camera = null;
        DomainAppear.stop(mc);
        if (mc.player != null) mc.setCameraEntity(mc.player);
        if (mc.screen instanceof DomainScreen) mc.setScreen(null);
    }

    /** Мир сменился (выход, смерть, отключение): режим гаснет. */
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!active) return;
        if (mc.level == null || mc.player == null || camera == null || camera.level() != mc.level) {
            if (mc.level == null) {
                active = false;
                camera = null;
                DomainClientState.clear();
            } else {
                // Тот же режим, новый мир клиента (переход измерения) — пересоздать камеру
                camera = new Marker(EntityType.MARKER, mc.level);
                place(camera);
                mc.setCameraEntity(camera);
            }
            return;
        }
        if (mc.getCameraEntity() != camera) mc.setCameraEntity(camera);
        // Чат, пауза и прочие окна закрылись — вернуть окно владений
        if (mc.screen == null) mc.setScreen(new DomainScreen());
    }

    /** Каждый кадр: плавное следование камеры за целью, без рывков между тактами. */
    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Pre event) {
        if (!active || camera == null) return;
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - lastFrame) / 1.0E9F);
        lastFrame = now;
        if (Minecraft.getInstance().screen instanceof DomainScreen screen) screen.frame(dt);
        clampFocus();
        float k = 1 - (float) Math.exp(-dt * 10);
        shownX += (focusX - shownX) * k;
        shownZ += (focusZ - shownZ) * k;
        shownYaw += Mth.wrapDegrees(yaw - shownYaw) * k;
        shownPitch += (pitch - shownPitch) * k;
        shownZoom += (zoom - shownZoom) * (1 - (float) Math.exp(-dt * 4));
        place(camera);
    }

    private static void clampFocus() {
        DomainManager.Plot plot = DomainClientState.plot();
        if (plot == null) return;
        BlockPos c = DomainClientState.center();
        double r = plot.radius(true) + 6;
        double dx = focusX - c.getX() - 0.5, dz = focusZ - c.getZ() - 0.5;
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d > r) {
            focusX = c.getX() + 0.5 + dx / d * r;
            focusZ = c.getZ() + 0.5 + dz / d * r;
        }
    }

    private static void place(Marker m) {
        Vec3 pos = cameraPos();
        m.setPos(pos.x, pos.y, pos.z);
        m.xo = m.xOld = pos.x;
        m.yo = m.yOld = pos.y;
        m.zo = m.zOld = pos.z;
        m.setYRot(shownYaw);
        m.setXRot(shownPitch);
        m.yRotO = shownYaw;
        m.xRotO = shownPitch;
    }

    /** Для сценария проверок: навести камеру на точку острова (смещение от центра). */
    public static void debugFocus(double dx, double dz, float newZoom, float newYaw) {
        BlockPos c = DomainClientState.center();
        focusX = c.getX() + 0.5 + dx;
        focusZ = c.getZ() + 0.5 + dz;
        zoom = newZoom;
        yaw = newYaw;
    }

    static double floorY() {
        return DomainClientState.center().getY();
    }

    /** Положение камеры: от точки на полу назад вдоль взгляда на {@code zoom}. */
    public static Vec3 cameraPos() {
        Vec3 f = forward(shownYaw, shownPitch);
        return new Vec3(shownX, floorY(), shownZ).subtract(f.scale(shownZoom));
    }

    static Vec3 forward(float yawDeg, float pitchDeg) {
        float y = yawDeg * Mth.DEG_TO_RAD, p = pitchDeg * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(y) * Mth.cos(p), -Mth.sin(p), Mth.cos(y) * Mth.cos(p));
    }

    static float shownYaw() {
        return shownYaw;
    }

    static float shownPitch() {
        return shownPitch;
    }

    /** Луч из камеры через точку экрана (координаты окна интерфейса). */
    public static Vec3 ray(double guiX, double guiY) {
        Minecraft mc = Minecraft.getInstance();
        double w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        double nx = guiX / w * 2 - 1, ny = 1 - guiY / h * 2;
        double tan = Math.tan(Math.toRadians(FOV / 2));
        Vec3 f = forward(shownYaw, shownPitch);
        float yr = shownYaw * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yr), 0, -Mth.sin(yr));
        Vec3 up = right.cross(f).normalize();
        return f.add(right.scale(nx * tan * w / h)).add(up.scale(ny * tan)).normalize();
    }

    /** Точка экрана для точки мира, или null — за камерой. */
    @Nullable
    public static double[] project(Vec3 world) {
        Minecraft mc = Minecraft.getInstance();
        double w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        Vec3 rel = world.subtract(cameraPos());
        Vec3 f = forward(shownYaw, shownPitch);
        float yr = shownYaw * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yr), 0, -Mth.sin(yr));
        Vec3 up = right.cross(f).normalize();
        double z = rel.dot(f);
        if (z < 0.5) return null;
        double tan = Math.tan(Math.toRadians(FOV / 2));
        double nx = rel.dot(right) / (z * tan * w / h), ny = rel.dot(up) / (z * tan);
        return new double[]{(nx + 1) / 2 * w, (1 - ny) / 2 * h};
    }

    /** Пересечение луча мыши с полом острова (y = пол + {@code dy}). */
    @Nullable
    public static Vec3 floorHit(double guiX, double guiY, double dy) {
        Vec3 dir = ray(guiX, guiY);
        if (dir.y > -1e-3) return null;
        Vec3 from = cameraPos();
        double t = (floorY() + dy - from.y) / dir.y;
        return t < 0 ? null : from.add(dir.scale(t));
    }

    // ===== Что скрыть в режиме камеры =====

    private static boolean chatLifted;

    /** Окно владений открыто — события строек и заказов показывает его лента, чат свободен. */
    @SubscribeEvent
    public static void onDomainMessage(net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System event) {
        if (!event.isOverlay() && Minecraft.getInstance().screen instanceof DomainScreen && DomainScreen.news(event.getMessage())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onGuiLayerPost(RenderGuiLayerEvent.Post event) {
        if (chatLifted && (event.getName().equals(VanillaGuiLayers.CHAT) || event.getName().equals(VanillaGuiLayers.OVERLAY_MESSAGE))) {
            event.getGuiGraphics().pose().popPose();
            chatLifted = false;
        }
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (active) event.setFOV(FOV);
    }

    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        if (active && event.getEntity() == Minecraft.getInstance().player) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (active) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (!active) return;
        var name = event.getName();
        boolean lift = name.equals(VanillaGuiLayers.OVERLAY_MESSAGE)
                || name.equals(VanillaGuiLayers.CHAT) && !(Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.ChatScreen);
        if (lift) {
            event.getGuiGraphics().pose().pushPose();
            event.getGuiGraphics().pose().translate(0, -DomainScreen.chatLift, 0);
            chatLifted = true;
            return;
        }
        if (name.equals(VanillaGuiLayers.CHAT) || name.equals(VanillaGuiLayers.OVERLAY_MESSAGE)
                || name.equals(VanillaGuiLayers.TITLE) || name.equals(VanillaGuiLayers.SUBTITLE_OVERLAY)) return;
        event.setCanceled(true);
    }
}
